package at.gymapp.tracker;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Handles the actions of the "Rückblick teilen" sheet. Returns a short message for the in-app toast, or null. */
final class Share {
    static final String INSTAGRAM = "com.instagram.android";
    /**
     * Facebook App ID for Instagram's official "share to story" hand-off (sticker directly on the story).
     * Leave empty until the app is registered at developers.facebook.com; then the sticker goes straight into a new story.
     */
    static final String FACEBOOK_APP_ID = "";

    private Share() {
    }

    static String run(Activity a, String base64, String kind, String action, String color) {
        boolean sticker = "sticker".equals(kind);
        byte[] png;
        try {
            png = Base64.decode(base64, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            return "Bild konnte nicht erstellt werden";
        }
        String name = sticker ? "gym-sticker.png" : "gym-rueckblick.png";
        File f = new File(ShareProvider.dir(a), name);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(png);
        } catch (Exception e) {
            return "Bild konnte nicht erstellt werden";
        }
        Uri uri = ShareProvider.uriFor(name);

        switch (action) {
            case "save":
                return saveToGallery(a, png, sticker) ? "In der Galerie gespeichert" : "Speichern fehlgeschlagen";
            case "copy":
                copy(a, uri);
                return "Kopiert";
            case "more":
                Intent send = sendIntent(uri);
                a.startActivity(Intent.createChooser(send, "Rückblick teilen"));
                return null;
            case "instagram":
                return instagram(a, uri, sticker, color);
            default:
                return null;
        }
    }

    private static Intent sendIntent(Uri uri) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(ClipData.newRawUri("", uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return send;
    }

    private static void copy(Activity a, Uri uri) {
        ClipboardManager cm = a.getSystemService(ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(ClipData.newUri(a.getContentResolver(), "Gym Rückblick", uri));
    }

    private static boolean installed(Activity a) {
        try {
            a.getPackageManager().getPackageInfo(INSTAGRAM, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static String instagram(Activity a, Uri uri, boolean sticker, String color) {
        if (!installed(a)) return "Instagram ist nicht installiert";

        if (!FACEBOOK_APP_ID.isEmpty()) {
            Intent story = new Intent("com.instagram.share.ADD_TO_STORY")
                    .setPackage(INSTAGRAM)
                    .putExtra("source_application", FACEBOOK_APP_ID)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (sticker) {
                story.setType("image/png");
                story.putExtra("interactive_asset_uri", uri);
                story.putExtra("top_background_color", "#1C1C1E");
                story.putExtra("bottom_background_color", "#000000");
                a.grantUriPermission(INSTAGRAM, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                story.setDataAndType(uri, "image/png");
            }
            try {
                a.startActivity(story);
                return null;
            } catch (Exception ignored) {
                // fall through to the hand-off below
            }
        }

        if (sticker) {
            // Strava-style: put the sticker on the clipboard, open Instagram's story camera, paste it on your photo.
            copy(a, uri);
            Intent camera = new Intent(Intent.ACTION_VIEW, Uri.parse("instagram://story-camera")).setPackage(INSTAGRAM);
            try {
                a.startActivity(camera);
            } catch (Exception e) {
                Intent launch = a.getPackageManager().getLaunchIntentForPackage(INSTAGRAM);
                if (launch != null) a.startActivity(launch);
            }
            return "Sticker kopiert. In der Story über die Tastatur einfügen.";
        }

        Intent send = sendIntent(uri).setPackage(INSTAGRAM);
        try {
            a.startActivity(send);
            return null;
        } catch (Exception e) {
            a.startActivity(Intent.createChooser(sendIntent(uri), "Rückblick teilen"));
            return null;
        }
    }

    private static boolean saveToGallery(Activity a, byte[] png, boolean sticker) {
        ContentResolver cr = a.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, (sticker ? "gym-sticker-" : "gym-rueckblick-") + System.currentTimeMillis() + ".png");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Gym");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri item = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (item == null) return false;
        try (OutputStream out = cr.openOutputStream(item)) {
            if (out == null) throw new java.io.IOException();
            out.write(png);
        } catch (Exception e) {
            cr.delete(item, null, null);
            return false;
        }
        v.clear();
        v.put(MediaStore.Images.Media.IS_PENDING, 0);
        cr.update(item, v, null, null);
        return true;
    }
}
