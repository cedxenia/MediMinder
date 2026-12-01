import javax.swing.BorderFactory;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;

/** Shared visual defaults for all MediMinder windows. */
public final class MediminderTheme {
    public static final Color BACKGROUND = new Color(242, 247, 249);
    public static final Color SURFACE = Color.WHITE;
    public static final Color TEXT = new Color(35, 57, 69);
    public static final Color MUTED_TEXT = new Color(77, 103, 117);
    public static final Color ACCENT = new Color(75, 143, 166);
    public static final Color BORDER = new Color(205, 220, 227);

    private static boolean installed;

    private MediminderTheme() {
    }

    public static synchronized void install() {
        if (installed) return;
        Font body = new Font("SansSerif", Font.PLAIN, 14);
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.font", body);
        UIManager.put("Button.font", body.deriveFont(Font.BOLD));
        UIManager.put("Button.background", SURFACE);
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.focus", new Color(220, 237, 243));
        UIManager.put("TextField.font", body);
        UIManager.put("TextField.background", SURFACE);
        UIManager.put("TextField.foreground", TEXT);
        UIManager.put("TextField.caretForeground", ACCENT);
        UIManager.put("TextArea.font", body);
        UIManager.put("TextArea.background", SURFACE);
        UIManager.put("TextArea.foreground", TEXT);
        UIManager.put("ComboBox.font", body);
        UIManager.put("ComboBox.background", SURFACE);
        UIManager.put("Table.font", body);
        UIManager.put("Table.foreground", TEXT);
        UIManager.put("Table.background", SURFACE);
        UIManager.put("Table.selectionBackground", new Color(220, 237, 243));
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("TableHeader.font", body.deriveFont(Font.BOLD));
        UIManager.put("OptionPane.messageFont", body);
        UIManager.put("OptionPane.buttonFont", body.deriveFont(Font.BOLD));
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        installed = true;
    }
}
