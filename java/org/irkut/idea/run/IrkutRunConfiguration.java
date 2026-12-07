package org.irkut.idea.run;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.Executor;
import com.intellij.execution.configurations.CommandLineState;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.configurations.RunProfileState;
import com.intellij.execution.configurations.RuntimeConfigurationError;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessHandlerFactory;
import com.intellij.execution.process.ProcessTerminatedListener;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.JDOMExternalizerUtil;
import com.intellij.openapi.util.InvalidDataException;
import com.intellij.openapi.util.WriteExternalException;
import org.jdom.Element;
import org.irkut.idea.diagnostics.IrkutCompilerLocator;
import org.irkut.idea.sdk.IrkutJavaExecutable;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;

public final class IrkutRunConfiguration extends RunConfigurationBase {
    private String inputPath = "";
    private String classpath = "";
    private boolean noOpt;
    private String modulePath = "";
    private String addModules = "";
    public String modulePath() { return modulePath; }
    public String addModules() { return addModules; }
    public void setModulePath(String value) { modulePath = value == null ? "" : value.strip(); }
    public void setAddModules(String value) { addModules = value == null ? "" : value.strip(); }
    private IrkutLaunchPlan.Mode mode = IrkutLaunchPlan.Mode.RUN;

    public IrkutRunConfiguration(Project project, ConfigurationFactory factory, String name) {
        super(project, factory, name);
    }

    public String inputPath() {
        return inputPath;
    }

    public void setInputPath(String inputPath) {
        this.inputPath = inputPath == null ? "" : inputPath.strip();
    }

    public String classpath() { return classpath; }
    public void setClasspath(String value) { classpath = value == null ? "" : value.strip(); }
    public boolean noOpt() { return noOpt; }
    public void setNoOpt(boolean value) { noOpt = value; }

    public IrkutLaunchPlan.Mode mode() {
        return mode;
    }

    public void setMode(IrkutLaunchPlan.Mode mode) {
        this.mode = mode == null ? IrkutLaunchPlan.Mode.RUN : mode;
    }

    @Override
    public @NotNull SettingsEditor<? extends IrkutRunConfiguration> getConfigurationEditor() {
        return new IrkutRunSettingsEditor(getProject());
    }

    @Override
    public void checkConfiguration() throws RuntimeConfigurationError {
        try {
            plan();
        } catch (IllegalArgumentException ex) {
            throw new RuntimeConfigurationError(ex.getMessage());
        }
    }

    private IrkutLaunchPlan.Command plan() {
        IrkutProjectSettings settings = IrkutProjectSettings.getInstance(getProject());
        Path source = IrkutLaunchPlan.source(inputPath, getProject().getBasePath());
        Path jar = IrkutCompilerLocator.find(getProject().getBasePath(), settings.sdkPath());
        boolean managed = IrkutLaunchPlan.gradleMode(mode);
        if (!managed && jar == null) throw new IllegalArgumentException(org.irkut.idea.ui.IrkutBundle.message("run.missing.jar"));
        var sdk = com.intellij.openapi.roots.ProjectRootManager.getInstance(getProject()).getProjectSdk();
        Path javaExecutable = IrkutJavaExecutable.require(settings.javaExecutable(),
                managed ? 27 : IrkutJavaExecutable.requiredVersion(jar), sdk == null ? null : sdk.getHomePath());
        Path gradle = IrkutLaunchPlan.findGradle(
                Files.isDirectory(source) ? source : source.getParent(), settings.gradleExecutable());
        return IrkutLaunchPlan.create(mode, source, jar, javaExecutable, gradle, classpath, noOpt, modulePath, addModules);
    }

    @Override
    public @Nullable RunProfileState getState(@NotNull Executor executor,
                                               @NotNull ExecutionEnvironment environment) throws ExecutionException {
        IrkutLaunchPlan.Command plan;
        try {
            plan = plan();
        } catch (IllegalArgumentException ex) {
            throw new ExecutionException(ex.getMessage(), ex);
        }
        return new CommandLineState(environment) {
            @Override
            protected @NotNull ProcessHandler startProcess() throws ExecutionException {
                GeneralCommandLine cmd = new GeneralCommandLine(plan.arguments());
                cmd.withWorkDirectory(plan.directory().toFile());
                cmd.withCharset(StandardCharsets.UTF_8);
                if (IrkutLaunchPlan.gradleMode(mode)) {
                    for (String arg : plan.arguments()) {
                        if (arg.startsWith("-Dorg.gradle.java.home="))
                            cmd.withEnvironment("JAVA_HOME", arg.substring("-Dorg.gradle.java.home=".length()));
                    }
                }
                ProcessHandler handler = ProcessHandlerFactory.getInstance().createColoredProcessHandler(cmd);
                ProcessTerminatedListener.attach(handler);
                return handler;
            }
        };
    }

    @Override
    public void readExternal(@NotNull Element element) throws InvalidDataException {
        super.readExternal(element);
        String path = JDOMExternalizerUtil.readField(element, "irkut.inputPath");
        setInputPath(path);
        setClasspath(JDOMExternalizerUtil.readField(element, "irkut.classpath"));
        setModulePath(JDOMExternalizerUtil.readField(element, "irkut.modulePath"));
        setAddModules(JDOMExternalizerUtil.readField(element, "irkut.addModules"));
        setNoOpt(Boolean.parseBoolean(JDOMExternalizerUtil.readField(element, "irkut.noOpt")));
        String value = JDOMExternalizerUtil.readField(element, "irkut.mode");
        try {
            setMode(value == null ? IrkutLaunchPlan.Mode.RUN : IrkutLaunchPlan.Mode.valueOf(value));
        } catch (IllegalArgumentException ex) {
            setMode(IrkutLaunchPlan.Mode.RUN);
        }
    }

    @Override
    public void writeExternal(@NotNull Element element) throws WriteExternalException {
        super.writeExternal(element);
        JDOMExternalizerUtil.writeField(element, "irkut.inputPath", inputPath);
        JDOMExternalizerUtil.writeField(element, "irkut.classpath", classpath);
        JDOMExternalizerUtil.writeField(element, "irkut.modulePath", modulePath);
        JDOMExternalizerUtil.writeField(element, "irkut.addModules", addModules);
        JDOMExternalizerUtil.writeField(element, "irkut.noOpt", Boolean.toString(noOpt));
        JDOMExternalizerUtil.writeField(element, "irkut.mode", mode.name());
    }
}
