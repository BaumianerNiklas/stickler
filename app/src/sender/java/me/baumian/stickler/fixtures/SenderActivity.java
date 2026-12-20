package me.baumian.stickler.fixtures;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;
import java.util.ArrayList;

public class SenderActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("Stickler test sender");
        text.setGravity(android.view.Gravity.CENTER);
        setContentView(text);
        if (state!=null) return;
        String mode=getIntent().getStringExtra("mode");
        String base="content://"+getPackageName()+".fixtures/";
        Intent share=new Intent(Intent.ACTION_SEND).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if ("mixed".equals(mode) || "animations".equals(mode)) {
            ArrayList<Uri> uris = new ArrayList<>();
            String[] files = "animations".equals(mode) ? new String[]{"flower.mp4","motion.gif","still.png"}
                : new String[]{"still.png","flower.mp4","wide.png"};
            for(String file : files) uris.add(Uri.parse(base+file));
            share.setAction(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
        } else {
            String name="video".equals(mode) ? "flower.mp4" : "gif".equals(mode) ? "motion.gif" : "still.png";
            Uri uri=Uri.parse(base+name);
            share.setType(getContentResolver().getType(uri)).putExtra(Intent.EXTRA_STREAM,uri);
        }
        if (getIntent().getBooleanExtra("chooser",false)) startActivity(Intent.createChooser(share,"Share test media"));
        else startActivity(share.setPackage(getPackageName().replaceFirst("\\.test$","")));
    }
}
