package org.irkut.idea.run;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import org.jetbrains.annotations.NotNull;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.GridLayout;

public final class IrkutRunSettingsEditor extends SettingsEditor<IrkutRunConfiguration> {
    private final JPanel panel;
    private final TextFieldWithBrowseButton input;
    private final JComboBox<IrkutLaunchPlan.Mode> mode;
    private final javax.swing.JTextField classpath = new javax.swing.JTextField();
    private final javax.swing.JTextField modulePath = new javax.swing.JTextField();
    private final javax.swing.JTextField addModules = new javax.swing.JTextField();
    private final javax.swing.JCheckBox noOpt = new javax.swing.JCheckBox("--no-opt");

    public IrkutRunSettingsEditor(Project project) {
        input = new TextFieldWithBrowseButton();
        input.addBrowseFolderListener(null, new FileChooserDescriptor(true, true, false, false, false, false));
        mode = new JComboBox<>(IrkutLaunchPlan.Mode.values());
        mode.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof IrkutLaunchPlan.Mode action) setText(IrkutBundle.message("run.mode." + action.name()));
                return this;
            }
        });
        panel = new JPanel(new GridLayout(6, 2, 8, 8));
        panel.add(new JLabel(IrkutBundle.message("run.input")));
        panel.add(input);
        panel.add(new JLabel(IrkutBundle.message("run.action")));
        panel.add(mode);
        panel.add(new JLabel(IrkutBundle.message("run.classpath")));
        panel.add(classpath);
        panel.add(new JLabel(IrkutBundle.message("run.modulepath")));
        panel.add(modulePath);
        panel.add(new JLabel(IrkutBundle.message("run.modules")));
        panel.add(addModules);
        panel.add(new JLabel(IrkutBundle.message("run.optimization")));
        panel.add(noOpt);
    }

    @Override
    protected void resetEditorFrom(@NotNull IrkutRunConfiguration config) {
        input.setText(config.inputPath());
        mode.setSelectedItem(config.mode());
        classpath.setText(config.classpath());
        modulePath.setText(config.modulePath());
        addModules.setText(config.addModules());
        noOpt.setSelected(config.noOpt());
    }

    @Override
    protected void applyEditorTo(@NotNull IrkutRunConfiguration config) {
        config.setInputPath(input.getText());
        config.setMode((IrkutLaunchPlan.Mode) mode.getSelectedItem());
        config.setClasspath(classpath.getText());
        config.setModulePath(modulePath.getText());
        config.setAddModules(addModules.getText());
        config.setNoOpt(noOpt.isSelected());
    }

    @Override
    protected @NotNull JComponent createEditor() {
        return panel;
    }
}
