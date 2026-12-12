package com.github.timothydowney.plugins.pipeline.npm;

import com.google.common.collect.ImmutableSet;
import hudson.EnvVars;
import hudson.Extension;
import hudson.FilePath;
import hudson.Launcher;
import hudson.model.Item;
import hudson.model.ItemGroup;
import hudson.model.Run;
import hudson.model.TaskListener;
import hudson.security.AccessControlled;
import hudson.util.ListBoxModel;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import jenkins.model.Jenkins;
import org.jenkinsci.lib.configprovider.ConfigProvider;
import org.jenkinsci.lib.configprovider.model.Config;
import org.jenkinsci.plugins.configfiles.ConfigFiles;
import org.jenkinsci.plugins.configfiles.custom.CustomConfig.CustomConfigProvider;
import org.jenkinsci.plugins.workflow.steps.Step;
import org.jenkinsci.plugins.workflow.steps.StepContext;
import org.jenkinsci.plugins.workflow.steps.StepDescriptor;
import org.jenkinsci.plugins.workflow.steps.StepExecution;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;
import org.kohsuke.stapler.AncestorInPath;
import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.verb.POST;

public class WithNPMStep extends Step {

    private String npmrcConfig;
    private String path;
    private boolean cleanup = true;

    @DataBoundConstructor
    public WithNPMStep() {}

    public String getNpmrcConfig() {
        return npmrcConfig;
    }

    @DataBoundSetter
    public void setNpmrcConfig(String npmrcConfig) {
        this.npmrcConfig = npmrcConfig;
    }

    public String getPath() {
        return path;
    }

    @DataBoundSetter
    public void setPath(String path) {
        this.path = path;
    }

    public boolean isCleanup() {
        return cleanup;
    }

    @DataBoundSetter
    public void setCleanup(boolean cleanup) {
        this.cleanup = cleanup;
    }

    @Override
    public StepExecution start(StepContext context) throws Exception {
        return new WithNPMStepExecution(context, this);
    }

    @Extension
    public static class DescriptorImpl extends StepDescriptor {

        /**
         * Fully qualified class name of the NodeJS plugin's npmrc config provider.
         * Looked up dynamically via {@link ConfigProvider#all()} so {@code pipeline-npm}
         * stays decoupled from {@code nodejs} when it is not installed.
         */
        static final String NODEJS_NPM_CONFIG_PROVIDER_CLASS =
                "jenkins.plugins.nodejs.configfiles.NPMConfig$NPMConfigProvider";

        @Override
        public String getFunctionName() {
            return "withNPM";
        }

        @Override
        public String getDisplayName() {
            return "Provide NPM environment";
        }

        @Override
        public boolean takesImplicitBlockArgument() {
            return true;
        }

        @Override
        public Set<Class<?>> getRequiredContext() {
            return ImmutableSet.of(TaskListener.class, FilePath.class, Launcher.class, EnvVars.class, Run.class);
        }

        @POST
        @Restricted(NoExternalUse.class) // Only for UI calls
        public ListBoxModel doFillNpmrcConfigItems(
                @AncestorInPath ItemGroup<?> context,
                @AncestorInPath Item project,
                @AncestorInPath AccessControlled ac) {
            ListBoxModel r = new ListBoxModel();
            if (project != null) {
                if (!project.hasPermission(Item.EXTENDED_READ)) {
                    return r;
                }
            } else {
                AccessControlled target = ac != null ? ac : Jenkins.get();
                if (!target.hasPermission(Item.CREATE) && !target.hasPermission(Jenkins.ADMINISTER)) {
                    return r;
                }
            }

            ItemGroup<?> effectiveContext =
                    context != null ? context : (project != null ? project.getParent() : Jenkins.get());
            r.add("--- Choose an npmrc config file ---", "");
            addConfigsForProviders(r, effectiveContext, getSupportedConfigProviders());
            return r;
        }

        static List<Class<? extends ConfigProvider>> getSupportedConfigProviders() {
            return getSupportedConfigProviders(ConfigProvider.all());
        }

        static List<Class<? extends ConfigProvider>> getSupportedConfigProviders(
                Collection<? extends ConfigProvider> installedProviders) {
            List<Class<? extends ConfigProvider>> providers = new ArrayList<>();
            for (ConfigProvider provider : installedProviders) {
                if (provider != null
                        && NODEJS_NPM_CONFIG_PROVIDER_CLASS.equals(
                                provider.getClass().getName())) {
                    providers.add(provider.getClass());
                }
            }
            providers.add(CustomConfigProvider.class);
            return providers;
        }

        static void addConfigsForProviders(
                ListBoxModel model, ItemGroup<?> context, Collection<Class<? extends ConfigProvider>> providerClasses) {
            Set<String> seenIds = new LinkedHashSet<>();
            for (Class<? extends ConfigProvider> providerClass : providerClasses) {
                for (Config config : ConfigFiles.getConfigsInContext(context, providerClass)) {
                    if (config != null && config.id != null && seenIds.add(config.id)) {
                        model.add(config.name, config.id);
                    }
                }
            }
        }
    }
}
