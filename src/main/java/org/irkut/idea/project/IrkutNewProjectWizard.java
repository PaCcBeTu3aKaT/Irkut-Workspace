package org.irkut.idea.project;

import com.intellij.ide.util.projectWizard.WizardContext;
import com.intellij.ide.wizard.AbstractNewProjectWizardStep;
import com.intellij.ide.wizard.NewProjectWizardStep;
import com.intellij.ide.wizard.language.LanguageGeneratorNewProjectWizard;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.projectRoots.JavaSdk;
import com.intellij.openapi.projectRoots.ProjectJdkTable;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.dsl.builder.Panel;
import kotlin.Unit;
import org.irkut.idea.diagnostics.IrkutCompilerLocator;
import org.irkut.idea.sdk.IrkutJavaExecutable;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.ui.IrkutBundle;
import org.irkut.idea.ui.IrkutIcons;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

public final class IrkutNewProjectWizard implements LanguageGeneratorNewProjectWizard {
    @Override public @NotNull String getName() { return "Irkut"; }
    @Override public @NotNull Icon getIcon() { return IrkutIcons.FILE; }
    @Override public int getOrdinal() { return 100; }
    @Override public boolean isEnabled(@NotNull WizardContext context) { return context.isCreatingNewProject(); }
    @Override public @NotNull NewProjectWizardStep createStep(@NotNull NewProjectWizardStep parent) { return new Step(parent); }

    private static final class Step extends AbstractNewProjectWizardStep {
        private final JComboBox<String> kind = new JComboBox<>(new String[]{msg("wizard.console"), msg("wizard.library"),
                msg("wizard.javafx"), msg("wizard.game2d"), msg("wizard.game3d"), msg("wizard.science"), msg("wizard.server")});
        private final JComboBox<String> build = new JComboBox<>(new String[]{msg("wizard.standalone"), "Gradle"});
        private final TextFieldWithBrowseButton sdk = new TextFieldWithBrowseButton();
        private final TextFieldWithBrowseButton java = new TextFieldWithBrowseButton();
        private final TextFieldWithBrowseButton gradle = new TextFieldWithBrowseButton();
        private final JCheckBox sample = new JCheckBox(msg("wizard.sample"), true);
        private final JCheckBox tests = new JCheckBox(msg("wizard.tests"), true);
        private final JCheckBox readme = new JCheckBox(msg("wizard.readme"), true);
        private final JCheckBox autoImport = new JCheckBox(msg("wizard.auto.import"), true);
        private final JComboBox<String> naming = new JComboBox<>(new String[]{msg("wizard.names.ru"), msg("wizard.names.en")});
        private final JComboBox<String> layout = new JComboBox<>(new String[]{msg("wizard.layout.minimal"), msg("wizard.layout.extended")});

        private Step(NewProjectWizardStep parent) {
            super(parent);
            naming.setSelectedIndex(IrkutBundle.language().equals("ru") ? 0 : 1);
            sdk.addBrowseFolderListener(null, FileChooserDescriptorFactory.createSingleFolderDescriptor());
            java.addBrowseFolderListener(null, FileChooserDescriptorFactory.createSingleFolderDescriptor());
            gradle.addBrowseFolderListener(null, FileChooserDescriptorFactory.createSingleFileDescriptor());
            for (var field : new TextFieldWithBrowseButton[]{sdk, java, gradle}) field.getTextField().setColumns(32);
            Path compiler = IrkutCompilerLocator.find(null);
            if (compiler != null) {
                Path dist = compiler.getParent();
                sdk.setText(dist != null && dist.getParent() != null && dist.getFileName().toString().equals("dist")
                        ? dist.getParent().toString() : compiler.toString());
            }
            Path executable = IrkutJavaExecutable.find("", 27, null);
            if (executable != null) {
                Path home = IrkutJavaExecutable.home(executable);
                if (home != null) java.setText(home.toString());
            }
            gradle.setEnabled(false);
            autoImport.setEnabled(false);
            build.addActionListener(event -> {
                gradle.setEnabled(build.getSelectedIndex() == 1);
                autoImport.setEnabled(build.getSelectedIndex() == 1);
            });
            kind.addActionListener(event -> {
                boolean required = selectedKind().requiresGradle();
                if (required) build.setSelectedIndex(1);
                build.setEnabled(!required);
                gradle.setEnabled(build.getSelectedIndex() == 1);
            });
        }

        private IrkutProjectGenerator.Kind selectedKind() {
            return IrkutProjectGenerator.Kind.values()[kind.getSelectedIndex()];
        }

        @Override public void setupUI(@NotNull Panel builder) {
            builder.row(msg("wizard.kind"), row -> { row.cell(kind); return Unit.INSTANCE; });
            builder.row(msg("wizard.build"), row -> { row.cell(build); return Unit.INSTANCE; });
            builder.row(msg("wizard.sdk"), row -> { row.cell(sdk); return Unit.INSTANCE; });
            builder.row("JDK 27+", row -> { row.cell(java); return Unit.INSTANCE; });
            builder.row(msg("wizard.gradle"), row -> { row.cell(gradle); return Unit.INSTANCE; });
            builder.row(msg("wizard.names"), row -> { row.cell(naming); return Unit.INSTANCE; });
            builder.row(msg("wizard.layout"), row -> { row.cell(layout); return Unit.INSTANCE; });
            builder.row("", row -> { row.cell(sample); return Unit.INSTANCE; });
            builder.row("", row -> { row.cell(tests); return Unit.INSTANCE; });
            builder.row("", row -> { row.cell(readme); return Unit.INSTANCE; });
            builder.row("", row -> { row.cell(autoImport); return Unit.INSTANCE; });
        }

        @Override public void setupProject(@NotNull Project project) {
            String base = project.getBasePath();
            if (base == null) throw new IllegalStateException("Project directory is unavailable");
            Path root = Path.of(base);
            Path sdkRoot = sdk.getText().isBlank() ? null : Path.of(sdk.getText().strip());
            var selectedKind = selectedKind();
            var selectedBuild = build.getSelectedIndex() == 0 ? IrkutProjectGenerator.Build.STANDALONE : IrkutProjectGenerator.Build.GRADLE;
            if (!sdk.getText().isBlank() && IrkutCompilerLocator.find(base, sdk.getText()) == null)
                throw new IllegalArgumentException(msg("wizard.invalid.sdk"));
            Path selectedJava = IrkutJavaExecutable.find(java.getText(), 27, null);
            if (!java.getText().isBlank() && selectedJava == null)
                throw new IllegalArgumentException(msg("wizard.invalid.java"));
            Path javaHome = selectedJava == null ? null : IrkutJavaExecutable.home(selectedJava);
            Sdk projectSdk = javaHome == null ? null : findOrCreateSdk(javaHome);
            try {
                var selectedNaming = naming.getSelectedIndex() == 0 ? IrkutProjectGenerator.Naming.RUSSIAN : IrkutProjectGenerator.Naming.ENGLISH;
                var selectedLayout = layout.getSelectedIndex() == 0 ? IrkutProjectGenerator.Layout.MINIMAL : IrkutProjectGenerator.Layout.EXTENDED;
                IrkutProjectGenerator.generate(root, new IrkutProjectGenerator.Options(project.getName(), selectedKind, selectedBuild,
                        sample.isSelected(), sdkRoot, selectedNaming, selectedLayout, tests.isSelected(), readme.isSelected()));
            } catch (IOException error) {
                throw new IllegalStateException(msg("wizard.create.error"), error);
            }
            IrkutProjectSettings.getInstance(project).update(sdk.getText(), java.getText(), gradle.getText());
            VirtualFile folder = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root);
            if (folder == null) return;
            folder.refresh(false, true);
            ApplicationManager.getApplication().runWriteAction(() -> {
                if (projectSdk != null) {
                    var table = ProjectJdkTable.getInstance();
                    if (Arrays.stream(table.getAllJdks()).noneMatch(jdk -> jdk == projectSdk)) table.addJdk(projectSdk);
                    ProjectRootManager.getInstance(project).setProjectSdk(projectSdk);
                }
                if (ModuleManager.getInstance(project).getModules().length != 0) return;
                var module = ModuleManager.getInstance(project).newModule(root.resolve(project.getName() + ".iml").toString(), "JAVA_MODULE");
                var model = ModuleRootManager.getInstance(module).getModifiableModel();
                var entry = model.addContentEntry(folder);
                VirtualFile sources = folder.findFileByRelativePath("src/main/irk");
                VirtualFile tests = folder.findFileByRelativePath("src/test/irk");
                if (sources != null) entry.addSourceFolder(sources, false);
                if (tests != null) entry.addSourceFolder(tests, true);
                model.inheritSdk();
                model.commit();
            });
            if (selectedBuild == IrkutProjectGenerator.Build.GRADLE && autoImport.isSelected()) {
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (project.isDisposed()) return;
                    var bridge = project.getService(IrkutGradleBridge.class);
                    if (bridge == null) return;
                    try {
                        bridge.link(project, root);
                    } catch (RuntimeException error) {
                        com.intellij.openapi.diagnostic.Logger.getInstance(IrkutNewProjectWizard.class).warn("Cannot link Gradle project", error);
                    }
                });
            }
        }
    }

    private static Sdk findOrCreateSdk(Path home) {
        String path = home.toAbsolutePath().normalize().toString().replace('\\', '/');
        for (Sdk sdk : ProjectJdkTable.getInstance().getAllJdks()) {
            String sdkHome = sdk.getHomePath();
            if (sdk.getSdkType() instanceof JavaSdk && sdkHome != null && sdkHome.replace('\\', '/').equals(path)) return sdk;
        }
        return JavaSdk.getInstance().createJdk("Irkut JDK " + home.getFileName(), path, false);
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
