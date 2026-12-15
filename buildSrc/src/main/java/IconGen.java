import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Base64;
import javax.imageio.ImageIO;

public class IconGen {
    private static BufferedImage readB64(File f) throws Exception {
        String b64 = new String(Files.readAllBytes(f.toPath()), "UTF-8");
        return ImageIO.read(new ByteArrayInputStream(Base64.getMimeDecoder().decode(b64)));
    }

    private static BufferedImage scaled(BufferedImage master, int canvas, int inner) {
        BufferedImage img = new BufferedImage(canvas, canvas, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int off = (canvas - inner) / 2;
        g.drawImage(master, off, off, inner, inner, null);
        g.dispose();
        return img;
    }

    public static void generate(File launcherB64, File notifB64, File resDir) throws Exception {
        BufferedImage master = readB64(launcherB64);
        String[] densities = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] sizes = {48, 72, 96, 144, 192};
        for (int i = 0; i < densities.length; i++) {
            int px = sizes[i];
            File dir = new File(resDir, "mipmap-" + densities[i]);
            dir.mkdirs();
            BufferedImage full = scaled(master, px, px);
            ImageIO.write(full, "png", new File(dir, "ic_launcher.png"));
            ImageIO.write(full, "png", new File(dir, "ic_launcher_round.png"));
            int fgSize = px * 108 / 48;
            // Logo at 2/3 of the adaptive canvas so the teal circle sits
            // inside the mask viewport with a white margin (white bg).
            BufferedImage fg = scaled(master, fgSize, fgSize * 2 / 3);
            ImageIO.write(fg, "png", new File(dir, "ic_launcher_foreground.png"));
        }
        // Status-bar / notification icon: white silhouette (alpha only used).
        BufferedImage notif = readB64(notifB64);
        File drawable = new File(resDir, "drawable");
        drawable.mkdirs();
        ImageIO.write(scaled(notif, 96, 96), "png", new File(drawable, "ic_notification.png"));
    }
}
