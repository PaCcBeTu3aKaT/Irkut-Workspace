package org.irkut.idea.color;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.ColorPicker;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.ui.IrkutBundle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.text.ParseException;
import java.util.List;

final class IrkutColorDialog extends DialogWrapper {
    private static final String HISTORY_KEY = "irkut.color.history.rgba";
    private final JPanel pickerHost = new JPanel(new BorderLayout());
    private final IrkutColorAlphaControls alpha = new IrkutColorAlphaControls(this::refresh);
    private final JLabel hex = new JLabel();
    private final Preview preview = new Preview();
    private final List<Color> history;
    private ColorPicker picker;
    private Disposable pickerLifetime;
    private Color result;
    private Color shown;

    IrkutColorDialog(@NotNull Project project, @NotNull Color initial) {
        super(project);
        var properties = PropertiesComponent.getInstance();
        String stored = properties.getValue(HISTORY_KEY);
        history = stored == null ? IrkutColorHistory.decodeLegacy(properties.getValue("ColorChooser.RecentColors")) : IrkutColorHistory.decode(stored);
        setTitle(IrkutBundle.message("color.change"));
        setOKButtonText(IrkutBundle.message("color.apply"));
        setCancelButtonText(IrkutBundle.message("color.cancel"));
        installPicker(initial);
        init();
        var timer = new Timer(75, e -> refresh());
        Disposer.register(getDisposable(), timer::stop);
        timer.start();
    }

    private void installPicker(Color color) {
        pickerHost.removeAll();
        if (pickerLifetime != null) Disposer.dispose(pickerLifetime);
        pickerLifetime = Disposer.newDisposable("Irkut color wheel");
        Disposer.register(getDisposable(), pickerLifetime);
        picker = new ColorPicker(pickerLifetime, IrkutColorHistory.withAlpha(color, 255), false);
        if (picker.getLayout() instanceof BorderLayout layout) {
            Component recent = layout.getLayoutComponent(BorderLayout.SOUTH);
            if (recent != null) picker.remove(recent);
        }
        pickerHost.add(picker, BorderLayout.CENTER);
        alpha.setValue(color.getAlpha());
        pickerHost.revalidate();
        pickerHost.repaint();
        refresh();
    }

    private Color selected() {
        return IrkutColorHistory.withAlpha(picker.getColor(), alpha.value());
    }

    private void refresh() {
        if (picker == null) return;
        Color color = selected();
        if (color.equals(shown)) return;
        shown = color;
        hex.setText("#" + IrkutColorHistory.hex(color));
        preview.repaint();
    }

    @Override protected @NotNull JComponent createCenterPanel() {
        var content = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        content.add(pickerHost, BorderLayout.CENTER);
        var lower = new JPanel();
        lower.setLayout(new BoxLayout(lower, BoxLayout.Y_AXIS));
        var opacity = new JPanel(new BorderLayout(JBUI.scale(8), 0));
        opacity.add(new JLabel(IrkutBundle.message("color.alpha")), BorderLayout.WEST);
        alpha.slider.setToolTipText(IrkutBundle.message("color.alpha.help"));
        alpha.number.setToolTipText(IrkutBundle.message("color.alpha.help"));
        opacity.add(alpha.slider, BorderLayout.CENTER);
        opacity.add(alpha.number, BorderLayout.EAST);
        lower.add(opacity);
        var values = new JPanel(new BorderLayout(JBUI.scale(8), 0));
        values.add(preview, BorderLayout.CENTER);
        values.add(hex, BorderLayout.EAST);
        lower.add(values);
        lower.add(Box.createVerticalStrut(JBUI.scale(8)));
        var title = new JLabel(IrkutBundle.message("color.recent"));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        lower.add(title);
        if (history.isEmpty()) {
            var empty = new JLabel(IrkutBundle.message("color.recent.empty"));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            lower.add(empty);
        } else {
            var palette = new JPanel(new GridLayout(0, 10, JBUI.scale(3), JBUI.scale(3)));
            for (Color color : history) {
                var button = new JButton(new ColorIcon(color));
                button.setMargin(JBUI.insets(2));
                button.setPreferredSize(JBUI.size(28, 26));
                button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                button.setToolTipText("#" + IrkutColorHistory.hex(color));
                button.getAccessibleContext().setAccessibleName(button.getToolTipText());
                button.addActionListener(e -> installPicker(color));
                palette.add(button);
            }
            for (int i = history.size(); i < 10 || i % 10 != 0; i++) palette.add(new JPanel());
            lower.add(palette);
        }
        content.add(lower, BorderLayout.SOUTH);
        return content;
    }

    @Override public @Nullable JComponent getPreferredFocusedComponent() {
        return picker == null ? null : picker.getPreferredFocusedComponent();
    }

    @Override protected void doOKAction() {
        try {
            alpha.commit();
        } catch (ParseException e) {
            setErrorText(IrkutBundle.message("color.alpha.help"));
            return;
        }
        result = selected();
        super.doOKAction();
    }

    @Nullable Color result() { return result; }

    void remember(Color color) {
        PropertiesComponent.getInstance().setValue(HISTORY_KEY, IrkutColorHistory.encode(IrkutColorHistory.remember(history, color)));
    }

    private final class Preview extends JComponent {
        @Override public Dimension getPreferredSize() { return JBUI.size(120, 23); }
        @Override protected void paintComponent(Graphics g) {
            if (shown != null) paintColor(g, shown, 0, 0, getWidth(), getHeight());
        }
    }

    private record ColorIcon(Color color) implements Icon {
        @Override public int getIconWidth() { return JBUI.scale(19); }
        @Override public int getIconHeight() { return JBUI.scale(19); }
        @Override public void paintIcon(Component c, Graphics g, int x, int y) {
            paintColor(g, color, x, y, getIconWidth(), getIconHeight());
        }
    }

    private static void paintColor(Graphics graphics, Color color, int x, int y, int width, int height) {
        Graphics g = graphics.create();
        try {
            int cell = JBUI.scale(5);
            for (int yy = 0; yy < height; yy += cell) {
                for (int xx = 0; xx < width; xx += cell) {
                    g.setColor(((xx / cell + yy / cell) & 1) == 0 ? new Color(210, 210, 210) : new Color(125, 125, 125));
                    g.fillRect(x + xx, y + yy, Math.min(cell, width - xx), Math.min(cell, height - yy));
                }
            }
            g.setColor(color);
            g.fillRect(x, y, width, height);
            g.setColor(new Color(128, 128, 128));
            g.drawRect(x, y, width - 1, height - 1);
        } finally { g.dispose(); }
    }
}
