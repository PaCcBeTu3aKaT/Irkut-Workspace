package org.irkut.idea.run;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.execution.configurations.ConfigurationTypeBase;
import com.intellij.openapi.util.NotNullLazyValue;
import org.irkut.idea.ui.IrkutIcons;

public final class IrkutRunConfigurationType extends ConfigurationTypeBase {
    public static final String ID = "IrkutRunConfiguration";

    public IrkutRunConfigurationType() {
        super(ID, "Irkut", IrkutBundle.message("run.description"),
                NotNullLazyValue.createValue(() -> IrkutIcons.FILE));
        addFactory(new IrkutRunConfigurationFactory(this));
    }
}
