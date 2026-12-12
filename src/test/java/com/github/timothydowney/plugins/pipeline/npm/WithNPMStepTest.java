package com.github.timothydowney.plugins.pipeline.npm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.Item;
import hudson.model.Result;
import hudson.security.ACL;
import hudson.security.ACLContext;
import hudson.util.ListBoxModel;
import java.net.URI;
import java.util.List;
import jenkins.model.Jenkins;
import org.htmlunit.HttpMethod;
import org.htmlunit.Page;
import org.htmlunit.WebRequest;
import org.jenkinsci.lib.configprovider.ConfigProvider;
import org.jenkinsci.lib.configprovider.model.Config;
import org.jenkinsci.plugins.configfiles.GlobalConfigFiles;
import org.jenkinsci.plugins.configfiles.custom.CustomConfig;
import org.jenkinsci.plugins.configfiles.json.JsonConfig;
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.jenkinsci.plugins.workflow.job.WorkflowRun;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockAuthorizationStrategy;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * Unit tests for WithNPMStep
 * @author downeyt
 *
 */
@WithJenkins
class WithNPMStepTest {

    @Test
    void testWithNPM(JenkinsRule rule) throws Exception {
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p");
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  withNPM(npmrcConfig: '" + createConfig(rule, "some content").id + "') {\n"
                        + "    echo(readFile('.npmrc'))\n"
                        + "  }\n"
                        + "  echo 'post-withNPM: fileExists=' + fileExists('.npmrc')\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("some content", b);
        rule.assertLogContains("post-withNPM: fileExists=false", b);
        rule.assertLogContains("Cleaned up temporary .npmrc", b);
    }

    @Test
    void testWithNPMMissingNpmrc(JenkinsRule rule) throws Exception {
        createConfig(rule, "some content");
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-missing");
        p.setDefinition(
                new CpsFlowDefinition("node {withNPM(npmrcConfig: 'missing') {echo(readFile('.npmrc'))}}", true));
        rule.assertBuildStatus(Result.FAILURE, p.scheduleBuild2(0));
    }

    @Test
    void testWithNPMBlankConfig(JenkinsRule rule) throws Exception {
        Config emptyConfig = createConfig(rule, "");
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-blank");
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  withNPM(npmrcConfig: '" + emptyConfig.id + "') {\n"
                        + "    echo 'inside-block: fileExists=' + fileExists('.npmrc')\n"
                        + "  }\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("inside-block: fileExists=true", b);
    }

    @Test
    void testWithNPMPreExistingNpmrcRestored(JenkinsRule rule) throws Exception {
        Config config = createConfig(rule, "managed registry config");
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-restore");
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  writeFile file: '.npmrc', text: 'original repo npmrc'\n"
                        + "  withNPM(npmrcConfig: '" + config.id + "') {\n"
                        + "    echo 'inside: ' + readFile('.npmrc')\n"
                        + "  }\n"
                        + "  echo 'restored: ' + readFile('.npmrc')\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("inside: managed registry config", b);
        rule.assertLogContains("restored: original repo npmrc", b);
        rule.assertLogContains("Restored original .npmrc", b);
    }

    @Test
    void testWithNPMCleanupDisabled(JenkinsRule rule) throws Exception {
        Config config = createConfig(rule, "retained config");
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-no-cleanup");
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  withNPM(npmrcConfig: '" + config.id + "', cleanup: false) {\n"
                        + "    echo 'inside: ' + readFile('.npmrc')\n"
                        + "  }\n"
                        + "  echo 'post: fileExists=' + fileExists('.npmrc')\n"
                        + "  echo 'post: ' + readFile('.npmrc')\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("post: fileExists=true", b);
        rule.assertLogContains("post: retained config", b);
    }

    @Test
    void testWithNPMSpecificPath(JenkinsRule rule) throws Exception {
        Config config = createConfig(rule, "subdir config");
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-path");
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  withNPM(npmrcConfig: '" + config.id + "', path: 'frontend') {\n"
                        + "    echo 'inside: fileExists=' + fileExists('frontend/.npmrc')\n"
                        + "    echo 'inside-content: ' + readFile('frontend/.npmrc')\n"
                        + "  }\n"
                        + "  echo 'post: fileExists=' + fileExists('frontend/.npmrc')\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("inside: fileExists=true", b);
        rule.assertLogContains("inside-content: subdir config", b);
        rule.assertLogContains("post: fileExists=false", b);
        rule.assertLogContains("Cleaned up temporary .npmrc", b);
    }

    @Test
    void testWithNPMEnvVar(JenkinsRule rule) throws Exception {
        Config config = createConfig(rule, "env var config");
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-env");
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  withNPM(npmrcConfig: '" + config.id + "') {\n"
                        + "    echo 'NPM_CONFIG_USERCONFIG=' + env.NPM_CONFIG_USERCONFIG\n"
                        + "  }\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("NPM_CONFIG_USERCONFIG=", b);
        rule.assertLogContains(".npmrc", b);
    }

    @Test
    void testDoFillNpmrcConfigItemsIncludesSupportedProvidersAndDeduplicates(JenkinsRule rule) throws Exception {
        Config customConfig = createConfig(rule, "custom npmrc content");

        ConfigProvider jsonProvider =
                rule.jenkins.getExtensionList(ConfigProvider.class).get(JsonConfig.JsonConfigProvider.class);
        Config extraConfig = new JsonConfig(
                jsonProvider.getProviderId() + "test-extra",
                "Extra Provider Config",
                "",
                "registry=https://example.test/");
        GlobalConfigFiles.get().save(extraConfig);

        // Verify addConfigsForProviders includes multiple providers (e.g. NPMConfigProvider + CustomConfigProvider)
        // and deduplicates repeated config IDs
        ListBoxModel model = new ListBoxModel();
        WithNPMStep.DescriptorImpl.addConfigsForProviders(
                model,
                rule.jenkins,
                List.of(
                        JsonConfig.JsonConfigProvider.class,
                        CustomConfig.CustomConfigProvider.class,
                        JsonConfig.JsonConfigProvider.class));
        List<String> values = model.stream().map(o -> o.value).toList();
        assertTrue(values.contains(extraConfig.id), "Expected additional provider config in dropdown: " + values);
        assertTrue(values.contains(customConfig.id), "Expected Custom provider config in dropdown: " + values);
        assertEquals(1, values.stream().filter(extraConfig.id::equals).count(), "Expected deduplicated config IDs");

        // Verify descriptor endpoint populates supported configs cleanly and excludes unrelated config types
        WorkflowJob p = rule.createProject(WorkflowJob.class, "p-snippet");
        try (JenkinsRule.WebClient wc = rule.createWebClient()) {
            WebRequest req = new WebRequest(
                    URI.create(rule.getURL() + "job/p-snippet/descriptorByName/" + WithNPMStep.class.getName()
                                    + "/fillNpmrcConfigItems")
                            .toURL(),
                    HttpMethod.POST);
            wc.addCrumb(req);
            Page page = wc.getPage(req);
            assertEquals(200, page.getWebResponse().getStatusCode());
            String json = page.getWebResponse().getContentAsString();
            assertTrue(json.contains(customConfig.id), "Expected custom config id in response: " + json);
            assertTrue(json.contains(customConfig.name), "Expected custom config name in response: " + json);
            assertFalse(json.contains(extraConfig.id), "Did not expect unrelated JsonConfig in response: " + json);
        }

        // Verify WithNPMStepExecution also consumes non-CustomConfig providers at runtime
        p.setDefinition(new CpsFlowDefinition(
                "node {\n"
                        + "  withNPM(npmrcConfig: '" + extraConfig.id + "') {\n"
                        + "    echo(readFile('.npmrc'))\n"
                        + "  }\n"
                        + "}",
                true));
        WorkflowRun b = rule.assertBuildStatusSuccess(p.scheduleBuild2(0));
        rule.assertLogContains("registry=https://example.test/", b);
    }

    @Test
    void testDoFillNpmrcConfigItemsEnforcesPermissions(JenkinsRule rule) throws Exception {
        Config config = createConfig(rule, "secret registry config");
        WorkflowJob job = rule.createProject(WorkflowJob.class, "p-perms");

        rule.jenkins.setSecurityRealm(rule.createDummySecurityRealm());
        rule.jenkins.setAuthorizationStrategy(new MockAuthorizationStrategy()
                .grant(Jenkins.ADMINISTER)
                .everywhere()
                .to("admin")
                .grant(Jenkins.READ, Item.READ, Item.EXTENDED_READ)
                .onItems(job)
                .to("config-reader")
                .grant(Jenkins.READ, Item.READ)
                .onItems(job)
                .to("basic-reader"));

        WithNPMStep.DescriptorImpl descriptor = rule.jenkins.getDescriptorByType(WithNPMStep.DescriptorImpl.class);

        try (ACLContext ignored =
                ACL.as2(hudson.model.User.getById("basic-reader", true).impersonate2())) {
            ListBoxModel denied = descriptor.doFillNpmrcConfigItems(rule.jenkins, job, job);
            assertTrue(denied.isEmpty(), "Expected empty ListBoxModel without Item.EXTENDED_READ");
        }

        try (ACLContext ignored =
                ACL.as2(hudson.model.User.getById("config-reader", true).impersonate2())) {
            ListBoxModel allowed = descriptor.doFillNpmrcConfigItems(rule.jenkins, job, job);
            assertTrue(
                    allowed.stream().anyMatch(o -> config.id.equals(o.value)),
                    "Expected config for user with Item.EXTENDED_READ");
        }

        try (ACLContext ignored =
                ACL.as2(hudson.model.User.getById("basic-reader", true).impersonate2())) {
            ListBoxModel deniedRoot = descriptor.doFillNpmrcConfigItems(rule.jenkins, null, rule.jenkins);
            assertTrue(deniedRoot.isEmpty(), "Expected empty ListBoxModel at root without CREATE/ADMINISTER");
        }

        try (ACLContext ignored =
                ACL.as2(hudson.model.User.getById("admin", true).impersonate2())) {
            ListBoxModel allowedRoot = descriptor.doFillNpmrcConfigItems(rule.jenkins, null, rule.jenkins);
            assertFalse(allowedRoot.isEmpty());
            assertTrue(allowedRoot.stream().anyMatch(o -> config.id.equals(o.value)));
        }
    }

    private Config createConfig(JenkinsRule rule, String content) {
        ConfigProvider configProvider =
                rule.jenkins.getExtensionList(ConfigProvider.class).get(CustomConfig.CustomConfigProvider.class);
        String id = configProvider.getProviderId() + "my-npmrc-" + System.nanoTime();
        Config config = new CustomConfig(id, "My File " + System.nanoTime(), "", content);

        GlobalConfigFiles globalConfigFiles =
                rule.jenkins.getExtensionList(GlobalConfigFiles.class).get(GlobalConfigFiles.class);
        globalConfigFiles.save(config);
        return config;
    }
}
