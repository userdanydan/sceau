import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Dessin original d'un cachet de cire rouge portant un « S » en relief ; aucun emblème officiel. */
public class MakeIcon {
    static BufferedImage draw(int n) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        double c = n / 2.0, r = n * 0.44;
        // Bord de cire irrégulier : rayon modulé par quelques harmoniques.
        Path2D.Double blob = new Path2D.Double();
        for (int i = 0; i <= 360; i++) {
            double a = Math.toRadians(i);
            double rr = r * (1 + 0.035 * Math.sin(7 * a + 0.6) + 0.025 * Math.sin(11 * a + 2.0) + 0.02 * Math.sin(3 * a));
            double x = c + rr * Math.cos(a), y = c + rr * Math.sin(a);
            if (i == 0) blob.moveTo(x, y); else blob.lineTo(x, y);
        }
        blob.closePath();
        g.setPaint(new RadialGradientPaint(new Point2D.Double(c * 0.8, c * 0.75), (float) (r * 1.3),
            new float[]{0f, 1f}, new Color[]{new Color(0xC8372D), new Color(0x7A1713)}));
        g.fill(blob);
        // Anneau en relief : trait clair puis foncé, décalés, pour l'effet d'emboutissage.
        double ri = r * 0.72;
        g.setStroke(new BasicStroke((float) (n * 0.022)));
        g.setColor(new Color(0x5E0F0C));
        g.draw(new Ellipse2D.Double(c - ri + n * 0.006, c - ri + n * 0.006, 2 * ri, 2 * ri));
        g.setColor(new Color(0xE2685C));
        g.draw(new Ellipse2D.Double(c - ri, c - ri, 2 * ri, 2 * ri));
        // Lettre S en relief.
        Font f = new Font("Georgia", Font.BOLD, (int) (n * 0.5));
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        String s = "S";
        float x = (float) (c - fm.stringWidth(s) / 2.0), y = (float) (c + (fm.getAscent() - fm.getDescent()) / 2.0);
        g.setColor(new Color(0x5E0F0C));
        g.drawString(s, x + n * 0.008f, y + n * 0.008f);
        g.setColor(new Color(0xE9877C));
        g.drawString(s, x, y);
        g.dispose();
        return img;
    }
    public static void main(String[] a) throws Exception {
        File dir = new File(a[0]); dir.mkdirs();
        int[][] sizes = {{16,1},{16,2},{32,1},{32,2},{128,1},{128,2},{256,1},{256,2},{512,1},{512,2}};
        for (int[] s : sizes) {
            int px = s[0] * s[1];
            String name = "icon_" + s[0] + "x" + s[0] + (s[1] == 2 ? "@2x" : "") + ".png";
            ImageIO.write(draw(px), "png", new File(dir, name));
        }
    }
}
