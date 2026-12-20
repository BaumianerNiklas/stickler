import com.android.aapt.Resources.XmlNode;
import com.android.apksig.ApkVerifier;
import com.android.tools.build.bundletool.model.AndroidManifest;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;

class VerifyRelease {
    static final String CERT = "625e7fcc22fa69327e0ae40bbdd7649e65922a5f0da3edd87a45853dd2b007fc";
    static final String INTERNET = "android.permission.INTERNET";

    static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }

    static String sha256(InputStream input) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        try (input) {
            input.transferTo(new DigestOutputStream(OutputStream.nullOutputStream(), digest));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static void checkSigner(java.security.cert.Certificate certificate) throws Exception {
        require(CERT.equals(sha256(new ByteArrayInputStream(certificate.getEncoded()))),
                "Unexpected release signing certificate");
    }

    static String run(String... command) throws Exception {
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        require(process.waitFor() == 0, command[0] + " failed: " + output);
        return output;
    }

    static void checkApk(Path tools, Path apk, String id, String version, int code) throws Exception {
        var result = new ApkVerifier.Builder(apk.toFile()).build().verify();
        require(result.isVerified() && result.getSignerCertificates().size() == 1,
                "Invalid APK signature: " + result.getAllErrors());
        checkSigner(result.getSignerCertificates().getFirst());
        String info = run(tools.resolve("aapt").toString(), "dump", "badging", apk.toString());
        require(info.startsWith("package: name='" + id + "' versionCode='" + code
                + "' versionName='" + version + "'"), "Wrong APK identity: " + info.lines().findFirst().orElse("missing package"));
        require(!info.contains("application-debuggable") && !info.contains(INTERNET),
                "APK is debuggable or requests INTERNET");
        run(tools.resolve("zipalign").toString(), "-c", "-P", "16", "4", apk.toString());
    }

    static void checkBundle(Path bundle, String id, String version, int code) throws Exception {
        try (var jar = new JarFile(bundle.toFile(), true)) {
            for (var entry : jar.stream().toList()) {
                String name = entry.getName();
                if (entry.isDirectory() || name.matches("META-INF/(MANIFEST\\.MF|[^/]+\\.(SF|RSA|DSA|EC))")) continue;
                // JarFile verifies each digest only after the entry has been read in full.
                try (var input = jar.getInputStream(entry)) {
                    input.transferTo(OutputStream.nullOutputStream());
                }
                var signers = entry.getCodeSigners();
                require(signers != null && signers.length == 1, "Missing or ambiguous AAB signer: " + name);
                checkSigner(signers[0].getSignerCertPath().getCertificates().getFirst());
            }
            var entry = jar.getJarEntry("base/manifest/AndroidManifest.xml");
            require(entry != null, "Missing AAB base manifest");
            var xml = XmlNode.parseFrom(jar.getInputStream(entry));
            var manifest = AndroidManifest.create(xml);
            require(id.equals(manifest.getPackageName()) && version.equals(manifest.getVersionName().orElseThrow())
                    && code == manifest.getVersionCode().orElseThrow(), "Wrong AAB package or version");
            require(!manifest.getEffectiveApplicationDebuggable() && !xml.toString().contains(INTERNET),
                    "AAB is debuggable or requests INTERNET");
        }
    }

    // ZIP alignment alone does not check the ELF load segments inside native libraries.
    static void checkLibraries(Path file) throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            for (var entry : zip.stream().toList()) {
                String name = entry.getName();
                if (!name.matches("(base/)?lib/(arm64-v8a|x86_64)/.+\\.so")) continue;
                try (var input = zip.getInputStream(entry)) {
                    var elf = ByteBuffer.wrap(input.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
                    require(elf.getInt(0) == 0x464c457f && elf.get(4) == 2 && elf.get(5) == 1,
                            "Expected little-endian ELF64: " + name);
                    int offset = Math.toIntExact(elf.getLong(32));
                    int stride = Short.toUnsignedInt(elf.getShort(54));
                    int count = Short.toUnsignedInt(elf.getShort(56));
                    boolean found = false;
                    for (int i = 0; i < count; i++, offset += stride) {
                        if (elf.getInt(offset) != 1) continue; // PT_LOAD
                        found = true;
                        require(elf.getLong(offset + 48) >= 16384, "Insufficient 16 KB alignment: " + name);
                    }
                    require(found, "No load segments: " + name);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path outputs = Path.of(args[1]);
        Path apk = outputs.resolve("apk/release/app-release.apk");
        Path bundle = outputs.resolve("bundle/release/app-release.aab");
        int code = Integer.parseInt(args[4]);
        require(Files.isRegularFile(apk) && Files.isRegularFile(bundle), "Run scripts/build-release.sh first");
        checkApk(Path.of(args[0]), apk, args[2], args[3], code);
        checkBundle(bundle, args[2], args[3], code);
        var sums = new StringBuilder();
        for (Path file : new Path[]{apk, bundle}) {
            checkLibraries(file);
            sums.append(sha256(Files.newInputStream(file))).append("  ").append(outputs.relativize(file)).append("\n");
        }
        Files.writeString(outputs.resolve("release-version.txt"), args[3] + "\n");
        Files.writeString(outputs.resolve("SHA256SUMS"), sums);
        System.out.printf("Verified %s %s (%d)%n%s", args[2], args[3], code, sums);
    }
}
