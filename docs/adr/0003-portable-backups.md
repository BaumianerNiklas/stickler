# Keep backups readable outside Stickler

People should be able to recover their stickers even if Stickler becomes unavailable. Store finished WebP files and a versioned JSON manifest in a ZIP archive so ordinary archive tools can extract the artwork. Stickler will need to support older manifest versions as the library evolves.
