package org.irkut.idea.sdk;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

final class IrkutSettingsForm extends JPanel {
    private int row;

    IrkutSettingsForm() {
        super(new GridBagLayout());
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    }

    void field(String text, JComponent field) {
        var label = new JLabel(text);
        label.setLabelFor(field);
        addRow(label, 0);
        addRow(field, 8);
    }

    void field(String text, JComponent field, JComponent status) {
        var label = new JLabel(text);
        label.setLabelFor(field);
        addRow(label, 0);
        addRow(field, 2);
        addRow(status, 8);
    }

    void section(String text) {
        var label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD));
        addRow(label, 6);
    }

    void component(JComponent component) { addRow(component, 8); }

    void help(String text, int rows) {
        var area = new JTextArea(text, rows, 22);
        area.setEditable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(UIManager.getFont("Label.font"));
        area.setForeground(UIManager.getColor("Label.foreground"));
        area.setBorder(null);
        addRow(area, 0);
    }

    void finish() {
        var filler = new GridBagConstraints();
        filler.gridx = 0;
        filler.gridy = row++;
        filler.weighty = 1;
        filler.fill = GridBagConstraints.BOTH;
        var spacer = new JPanel();
        spacer.setOpaque(false);
        add(spacer, filler);
    }

    private void addRow(JComponent component, int bottom) {
        component.setMinimumSize(new Dimension(0, component.getPreferredSize().height));
        var c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row++;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(0, 0, bottom, 0);
        add(component, c);
    }
}
