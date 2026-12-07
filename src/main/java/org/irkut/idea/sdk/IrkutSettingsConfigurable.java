package org.irkut.idea.sdk;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.util.Objects;

public final class IrkutSettingsConfigurable implements Configurable {
    private final Project project;
    private JPanel panel;
    private TextFieldWithBrowseButton sdkPath;
    private TextFieldWithBrowseButton javaExecutable;
    private TextFieldWithBrowseButton gradleExecutable;
    private javax.swing.JCheckBox managedDiagnostics;
    private javax.swing.JCheckBox colorPreview;
    private javax.swing.JCheckBox smartLayout, smartHomoglyphs;
    private javax.swing.JTextField diagnosticsClasspath;
    private javax.swing.JComboBox<String> uiLanguage;

    public IrkutSettingsConfigurable(Project project) {
        this.project = project;
    }

    @Override
    public @Nls String getDisplayName() {
        return "Irkut Workspace";
    }

    @Override
    public @Nullable JComponent createComponent() {
        sdkPath = new TextFieldWithBrowseButton();
        sdkPath.addBrowseFolderListener(null, FileChooserDescriptorFactory.createSingleFolderDescriptor());
        javaExecutable = new TextFieldWithBrowseButton();
        javaExecutable.addBrowseFolderListener(null, new com.intellij.openapi.fileChooser.FileChooserDescriptor(true, true, false, false, false, false));
        gradleExecutable = new TextFieldWithBrowseButton();
        gradleExecutable.addBrowseFolderListener(null, FileChooserDescriptorFactory.createSingleFileDescriptor());
        managedDiagnostics = new javax.swing.JCheckBox(IrkutBundle.message("settings.enable"));
        colorPreview = new javax.swing.JCheckBox(IrkutBundle.message("color.enable"));
        smartLayout = new javax.swing.JCheckBox(IrkutBundle.message("smart.enable.layout"));
        smartHomoglyphs = new javax.swing.JCheckBox(IrkutBundle.message("smart.enable.homoglyph"));
        diagnosticsClasspath = new JTextField(22);
        diagnosticsClasspath.setToolTipText(IrkutBundle.message("settings.classpath.tip"));
        uiLanguage = new javax.swing.JComboBox<>(new String[]{"Русский", "English"});
        for (var field : new TextFieldWithBrowseButton[]{sdkPath, javaExecutable, gradleExecutable}) {
            field.getTextField().setColumns(22);
        }
        var form = new IrkutSettingsForm();
        panel = form;
        form.field(IrkutBundle.message("settings.sdk"), sdkPath);
        form.field(IrkutBundle.message("settings.java"), javaExecutable);
        form.field(IrkutBundle.message("settings.gradle"), gradleExecutable);
        form.field(IrkutBundle.message("settings.managed"), managedDiagnostics);
        form.field(IrkutBundle.message("settings.classpath"), diagnosticsClasspath);
        form.field(IrkutBundle.message("settings.language"), uiLanguage);
        form.field(IrkutBundle.message("color.settings"), colorPreview);
        form.field(IrkutBundle.message("smart.settings"), smartLayout);
        form.field("", smartHomoglyphs);
        var descriptor = com.intellij.ide.plugins.PluginManagerCore.getPlugin(com.intellij.openapi.extensions.PluginId.getId("org.irkut.idea"));
        if (descriptor != null) form.help(IrkutBundle.message("settings.version") + descriptor.getVersion(), 1);
        form.help(IrkutBundle.message("settings.jar"), 2);
        form.help(IrkutBundle.message("settings.search"), 4);
        form.help(IrkutBundle.message("settings.restart"), 3);
        form.finish();
        reset();
        return panel;
    }

    @Override
    public boolean isModified() {
        IrkutProjectSettings state = IrkutProjectSettings.getInstance(project);
        return panel != null && (!Objects.equals(selectedLanguage(), IrkutBundle.language())
                || !Objects.equals(sdkPath.getText().strip(), state.sdkPath())
                || !Objects.equals(javaExecutable.getText().strip(), state.javaExecutable())
                || !Objects.equals(gradleExecutable.getText().strip(), state.gradleExecutable())
                || managedDiagnostics.isSelected() != state.managedDiagnostics()
                || colorPreview.isSelected() != state.colorPreview()
                || smartLayout.isSelected() != state.smartLayout()
                || smartHomoglyphs.isSelected() != state.smartHomoglyphs()
                || !Objects.equals(diagnosticsClasspath.getText().strip(), state.diagnosticsClasspath()));
    }

    private String selectedLanguage() { return uiLanguage.getSelectedIndex() == 1 ? "en" : "ru"; }

    @Override
    public void apply() {
        IrkutBundle.setLanguage(selectedLanguage());
        IrkutProjectSettings.getInstance(project).update(
                sdkPath.getText(), javaExecutable.getText(), gradleExecutable.getText(),
                managedDiagnostics.isSelected(), diagnosticsClasspath.getText());
        IrkutProjectSettings.getInstance(project).setColorPreview(colorPreview.isSelected());
        IrkutProjectSettings.getInstance(project).setSmartInput(smartLayout.isSelected(), smartHomoglyphs.isSelected());
        com.intellij.codeInsight.daemon.DaemonCodeAnalyzer.getInstance(project).restart();
    }

    @Override
    public void reset() {
        IrkutProjectSettings state = IrkutProjectSettings.getInstance(project);
        uiLanguage.setSelectedIndex(IrkutBundle.language().equals("en") ? 1 : 0);
        sdkPath.setText(state.sdkPath());
        javaExecutable.setText(state.javaExecutable());
        gradleExecutable.setText(state.gradleExecutable());
        managedDiagnostics.setSelected(state.managedDiagnostics());
        colorPreview.setSelected(state.colorPreview());
        smartLayout.setSelected(state.smartLayout());
        smartHomoglyphs.setSelected(state.smartHomoglyphs());
        diagnosticsClasspath.setText(state.diagnosticsClasspath());
    }

    @Override
    public void disposeUIResources() {
        panel = null;
        sdkPath = null;
        javaExecutable = null;
        gradleExecutable = null;
        managedDiagnostics = null;
        colorPreview = null;
        smartLayout = null;
        smartHomoglyphs = null;
        diagnosticsClasspath = null;
        uiLanguage = null;
    }
}
