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
    private javax.swing.JLabel sdkStatus, javaStatus, gradleStatus, languageNotice;
    private javax.swing.JButton checkTools;
    private java.util.concurrent.Future<?> probe;
    private int generation;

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
        sdkPath.getTextField().setToolTipText(IrkutBundle.message("settings.jar"));
        javaExecutable.getTextField().setToolTipText(IrkutBundle.message("settings.search"));
        form.section(IrkutBundle.message("settings.section.tools"));
        sdkStatus = new javax.swing.JLabel();
        javaStatus = new javax.swing.JLabel();
        gradleStatus = new javax.swing.JLabel();
        form.field(IrkutBundle.message("settings.sdk"), sdkPath, sdkStatus);
        form.field(IrkutBundle.message("settings.java"), javaExecutable, javaStatus);
        form.field(IrkutBundle.message("settings.gradle"), gradleExecutable, gradleStatus);
        checkTools = new javax.swing.JButton(IrkutBundle.message("settings.check"));
        checkTools.addActionListener(e -> checkTools());
        form.component(checkTools);
        form.section(IrkutBundle.message("settings.section.diagnostics"));
        form.field(IrkutBundle.message("settings.managed"), managedDiagnostics);
        form.field(IrkutBundle.message("settings.classpath"), diagnosticsClasspath);
        form.section(IrkutBundle.message("settings.section.interface"));
        languageNotice = new javax.swing.JLabel(IrkutBundle.message("settings.language.changed"));
        form.field(IrkutBundle.message("settings.language"), uiLanguage, languageNotice);
        uiLanguage.addActionListener(e -> languageNotice.setVisible(!Objects.equals(selectedLanguage(), IrkutBundle.language())));
        form.field(IrkutBundle.message("color.settings"), colorPreview);
        form.field(IrkutBundle.message("smart.settings"), smartLayout);
        form.field("", smartHomoglyphs);
        var descriptor = com.intellij.ide.plugins.PluginManagerCore.getPlugin(com.intellij.openapi.extensions.PluginId.getId("org.irkut.idea"));
        form.section(IrkutBundle.message("settings.section.about"));
        if (descriptor != null) form.component(new javax.swing.JLabel(IrkutBundle.message("settings.version") + descriptor.getVersion()));
        var repository = new JTextField("https://github.com/PaCcBeTu3aKaT/Irkut-Workspace/releases/latest/download/updatePlugins.xml");
        repository.setEditable(false);
        repository.setToolTipText(IrkutBundle.message("settings.updates.tip"));
        form.field(IrkutBundle.message("settings.updates"), repository);
        var listener = new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { invalidateProbe(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { invalidateProbe(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { invalidateProbe(); }
        };
        for (var field : new TextFieldWithBrowseButton[]{sdkPath, javaExecutable, gradleExecutable})
            field.getTextField().getDocument().addDocumentListener(listener);
        form.finish();
        reset();
        return panel;
    }

    private void invalidateProbe() {
        generation++;
        if (probe != null) probe.cancel(true);
        if (panel == null || sdkStatus == null) return;
        for (var label : new javax.swing.JLabel[]{sdkStatus, javaStatus, gradleStatus}) {
            label.setText(IrkutBundle.message("settings.unchecked"));
            label.setToolTipText(null);
        }
        checkTools.setEnabled(true);
    }

    private record Check(String key, String detail) {}

    private void showCheck(javax.swing.JLabel label, Check result) {
        label.setText(IrkutBundle.message(result.key()) + (result.key().equals("settings.java.found") && result.detail() != null ? " · " + result.detail().split(" · ", 2)[0] : ""));
        label.setToolTipText(result.detail());
    }

    private void checkTools() {
        if (panel == null || project.isDisposed()) return;
        invalidateProbe();
        int current = generation;
        String sdk = sdkPath.getText().strip(), configuredJava = javaExecutable.getText().strip(), gradle = gradleExecutable.getText().strip();
        String base = project.getBasePath();
        var projectSdk = com.intellij.openapi.roots.ProjectRootManager.getInstance(project).getProjectSdk();
        String home = projectSdk == null ? null : projectSdk.getHomePath();
        checkTools.setEnabled(false);
        for (var label : new javax.swing.JLabel[]{sdkStatus, javaStatus, gradleStatus})
            label.setText(IrkutBundle.message("workspace.working"));
        probe = com.intellij.openapi.application.ApplicationManager.getApplication().executeOnPooledThread(() -> {
            Check compiler, runtime, gradleResult;
            int required = 27;
            try {
                var jar = org.irkut.idea.diagnostics.IrkutCompilerLocator.find(base, sdk);
                if (jar == null) compiler = new Check("settings.sdk.missing", sdk);
                else {
                    required = IrkutJavaExecutable.requiredVersion(jar);
                    compiler = new Check("settings.sdk.found", jar.toString());
                }
            } catch (RuntimeException ex) { compiler = new Check("settings.sdk.invalid", ex.getMessage()); }
            try {
                var executable = IrkutJavaExecutable.find(configuredJava, required, home);
                runtime = executable == null ? new Check("settings.java.missing", "Java " + required + "+")
                        : new Check("settings.java.found", "Java " + IrkutJavaExecutable.version(executable) + " · " + executable);
            } catch (RuntimeException ex) { runtime = new Check("settings.java.missing", ex.getMessage()); }
            try {
                if (!gradle.isBlank()) {
                    var path = java.nio.file.Path.of(gradle).toAbsolutePath().normalize();
                    gradleResult = new Check(java.nio.file.Files.isRegularFile(path) ? "settings.gradle.file" : "settings.gradle.missing", path.toString());
                } else {
                    boolean windows = System.getProperty("os.name","").toLowerCase(java.util.Locale.ROOT).contains("win");
                    var wrapper = base == null ? null : java.nio.file.Path.of(base).resolve(windows ? "gradlew.bat" : "gradlew");
                    gradleResult = wrapper != null && java.nio.file.Files.isRegularFile(wrapper)
                            ? new Check("settings.gradle.wrapper", wrapper.toString())
                            : new Check("settings.gradle.auto", null);
                }
            } catch (RuntimeException ex) { gradleResult = new Check("settings.gradle.missing", ex.getMessage()); }
            Check c = compiler, j = runtime, g = gradleResult;
            javax.swing.SwingUtilities.invokeLater(() -> {
                if (panel == null || project.isDisposed() || generation != current) return;
                showCheck(sdkStatus, c);
                showCheck(javaStatus, j);
                showCheck(gradleStatus, g);
                checkTools.setEnabled(true);
            });
        });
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
        languageNotice.setVisible(false);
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
        languageNotice.setVisible(false);
        checkTools();
    }

    @Override
    public void disposeUIResources() {
        generation++;
        if (probe != null) probe.cancel(true);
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
