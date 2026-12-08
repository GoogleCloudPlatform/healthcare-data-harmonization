/*
 * Copyright 2023 Google LLC.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.google.cloud.verticals.foundations.dataharmonization.integration;

import static com.google.common.truth.Truth.assertThat;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertThrows;

import com.google.cloud.verticals.foundations.dataharmonization.builtins.Builtins;
import com.google.cloud.verticals.foundations.dataharmonization.builtins.BuiltinsConfig;
import com.google.cloud.verticals.foundations.dataharmonization.data.Data;
import com.google.cloud.verticals.foundations.dataharmonization.data.NullData;
import com.google.cloud.verticals.foundations.dataharmonization.exceptions.ImportException;
import com.google.cloud.verticals.foundations.dataharmonization.exceptions.NoMatchingOverloadsException;
import com.google.cloud.verticals.foundations.dataharmonization.imports.ImportPath;
import com.google.cloud.verticals.foundations.dataharmonization.imports.Loader;
import com.google.cloud.verticals.foundations.dataharmonization.init.Engine;
import com.google.cloud.verticals.foundations.dataharmonization.init.initializer.ExternalConfigExtractor;
import com.google.cloud.verticals.foundations.dataharmonization.init.initializer.InlineConfigExtractor;
import com.google.cloud.verticals.foundations.dataharmonization.integration.mocking.MockingTestPlugin;
import com.google.cloud.verticals.foundations.dataharmonization.integration.plugin.TestLoaderPlugin;
import com.google.cloud.verticals.foundations.dataharmonization.integration.plugin.TestLoaderPlugin.ResourceLoader;
import com.google.cloud.verticals.foundations.dataharmonization.plugin.Plugin;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Integration tests for Builtins interpretation of BuiltinsConfig. */
@RunWith(JUnit4.class)
public class BuiltinsConfigTest {

  private static final AtomicBoolean disallowedClassImportInitialized = new AtomicBoolean(false);
  private static final AtomicBoolean defaultConfigCanParseInitialized = new AtomicBoolean(false);
  private static final AtomicBoolean allowlistCanParseInitialized = new AtomicBoolean(false);

  @Test
  public void noFsFuncs_doesNotRegisterThem() throws IOException {
    BuiltinsConfig config = BuiltinsConfig.builder().setAllowFsFuncs(false).build();
    Builtins builtins = new Builtins(config);

    ImportPath file =
        ImportPath.of(
            ResourceLoader.TEST_LOADER,
            Path.of("/tests/builtinsconfig/files.wstl"),
            Path.of("/tests/builtinsconfig/"));

    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(file),
                ImmutableList.of(new TestLoaderPlugin(), builtins))
            .initialize()
            .build()) {
      NoMatchingOverloadsException ex =
          assertThrows(
              NoMatchingOverloadsException.class, () -> engine.transform(NullData.instance));
      assertThat(ex).hasMessageThat().contains("Unknown function loadText");
    }
  }

  @Test
  public void fsFuncs_doesRegisterThem() throws IOException {
    BuiltinsConfig config = BuiltinsConfig.builder().setAllowFsFuncs(true).build();
    Builtins builtins = new Builtins(config);

    ImportPath file =
        ImportPath.of(
            ResourceLoader.TEST_LOADER,
            Path.of("/tests/builtinsconfig/files.wstl"),
            Path.of("/tests/builtinsconfig/"));

    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(file),
                ImmutableList.of(new TestLoaderPlugin(), builtins))
            .initialize()
            .build()) {
      Data result = engine.transform(NullData.instance);
      assertThat(result.toString()).contains("loadText(\"./files.wstl\")");
    }
  }

  @Test
  public void pluginAllowlist_testPluginNotAllowed_throws() throws IOException {
    BuiltinsConfig config =
        BuiltinsConfig.builder()
            .setImportablePluginAllowlist(ImmutableSet.of("bingo", "bango", "bongo"))
            .build();
    Builtins builtins = new Builtins(config);

    ImportPath file =
        ImportPath.of(
            ResourceLoader.TEST_LOADER,
            Path.of("/tests/builtinsconfig/imports.wstl"),
            Path.of("/tests/builtinsconfig/"));

    ImportException ex =
        assertThrows(
            ImportException.class,
            () ->
                new Engine.Builder(
                        ExternalConfigExtractor.of(file),
                        ImmutableList.of(new TestLoaderPlugin(), builtins))
                    .initialize()
                    .build());
    assertThat(ex)
        .hasMessageThat()
        .contains(
            "Plugin class"
                + " com.google.cloud.verticals.foundations.dataharmonization.integration.mocking.MockingTestPlugin"
                + " is not allowed. To permit it, add it to"
                + " BuiltinsConfig.importablePluginAllowlist or use"
                + " BuiltinsConfig.trustedDefaults() for trusted configs. Known plugins:\n"
                + "  bango\n"
                + "  bingo\n"
                + "  bongo");
  }

  @Test
  public void pluginAllowlist_testPluginAllowed_imports() throws IOException {
    BuiltinsConfig config =
        BuiltinsConfig.builder()
            .setImportablePluginAllowlist(ImmutableSet.of(MockingTestPlugin.class.getName()))
            .build();
    Builtins builtins = new Builtins(config);

    ImportPath file =
        ImportPath.of(
            ResourceLoader.TEST_LOADER,
            Path.of("/tests/builtinsconfig/imports.wstl"),
            Path.of("/tests/builtinsconfig/"));

    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(file),
                ImmutableList.of(new TestLoaderPlugin(), builtins))
            .initialize()
            .build()) {
      Data result = engine.transform(NullData.instance);
      assertThat(result.toString()).contains("foo");
    }
  }

  @Test
  public void defaultConfig_loadText_isUnknown() throws IOException {
    assertUnknownFunctionWithDefaultBuiltins("files.wstl", "loadText");
  }

  @Test
  public void defaultConfig_loadJson_isUnknown() throws IOException {
    assertUnknownFunctionWithDefaultBuiltins("load_json.wstl", "loadJson");
  }

  @Test
  public void defaultConfig_listFiles_isUnknown() throws IOException {
    assertUnknownFunctionWithDefaultBuiltins("list_files.wstl", "listFiles");
  }

  @Test
  public void defaultConfig_fileExists_isUnknown() throws IOException {
    assertUnknownFunctionWithDefaultBuiltins("file_exists.wstl", "fileExists");
  }

  @Test
  public void defaultConfig_fileImport_fails() throws IOException {
    Engine.Builder builder =
        new Engine.Builder(
            ExternalConfigExtractor.of(testResource("file_import.wstl")),
            ImmutableList.of(new TestLoaderPlugin(), new Builtins()));

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, builder::initialize);
    assertThat(ex).hasMessageThat().contains("Loader file for import");
  }

  @Test
  public void defaultConfig_classImport_fails() throws IOException {
    Engine.Builder builder =
        new Engine.Builder(
            ExternalConfigExtractor.of(testResource("imports.wstl")),
            ImmutableList.of(new TestLoaderPlugin(), new Builtins()));

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, builder::initialize);
    assertThat(ex).hasMessageThat().contains("Loader class for import");
  }

  @Test
  public void defaultSingleArgEngineBuilder_failsClosed() throws IOException {
    Engine.Builder builder =
        new Engine.Builder(ExternalConfigExtractor.of(testResource("imports.wstl")))
            .withDefaultPlugins(new TestLoaderPlugin());

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, builder::initialize);
    assertThat(ex).hasMessageThat().contains("Loader class for import");
  }

  @Test
  public void trustedDefaults_restoresFsFuncsAndImports() throws IOException {
    Builtins builtins = new Builtins(BuiltinsConfig.trustedDefaults().build());

    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(testResource("files.wstl")),
                ImmutableList.of(new TestLoaderPlugin(), builtins))
            .initialize()
            .build()) {
      assertThat(engine.transform(NullData.instance).toString())
          .contains("loadText(\"./files.wstl\")");
    }

    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(testResource("imports.wstl")),
                ImmutableList.of(new TestLoaderPlugin(), builtins))
            .initialize()
            .build()) {
      assertThat(engine.transform(NullData.instance).toString()).contains("foo");
    }
  }

  @Test
  public void defaultConfig_mockConfigClassImport_fails() throws IOException {
    Engine.Builder builder =
        new Engine.Builder(
                ExternalConfigExtractor.of(testResource("files.wstl")),
                ImmutableList.of(new TestLoaderPlugin(), new Builtins()))
            .addMock(ExternalConfigExtractor.of(testResource("imports.wstl")));

    IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, builder::initialize);
    assertThat(ex).hasMessageThat().contains("Loader class for import");
  }

  @Test
  public void trustedDefaults_appliesToMockConfigs() throws IOException {
    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(testResource("files.wstl")),
                ImmutableList.of(
                    new TestLoaderPlugin(), new Builtins(BuiltinsConfig.trustedDefaults().build())))
            .addMock(ExternalConfigExtractor.of(testResource("imports.wstl")))
            .initialize()
            .build()) {
      assertThat(engine.transform(NullData.instance).toString())
          .contains("loadText(\"./files.wstl\")");
    }
  }

  @Test
  public void pluginAllowlist_disallowedClassImport_doesNotInitializeClass() {
    String trackingClassName = DisallowedClassImportTrackingPlugin.class.getName();
    BuiltinsConfig config =
        BuiltinsConfig.builder()
            .setImportablePluginAllowlist(ImmutableSet.of("com.example.AllowedPlugin"))
            .build();
    Engine.Builder builder =
        new Engine.Builder(
            InlineConfigExtractor.of(
                "import \"class://" + trackingClassName + "\"\n",
                testResource("inline.wstl"),
                /* throwTranspilationException= */ true),
            ImmutableList.of(new Builtins(config)));

    ImportException ex = assertThrows(ImportException.class, builder::initialize);

    assertThat(ex)
        .hasMessageThat()
        .contains("Plugin class " + trackingClassName + " is not allowed.");
    assertThat(disallowedClassImportInitialized.get()).isFalse();
  }

  @Test
  public void defaultConfig_nonClassLoaderImportNamedLikeClass_doesNotInitializeClass() {
    String trackingClassName = DefaultConfigCanParseTrackingPlugin.class.getName();
    Loader inMemoryLoader =
        new Loader() {
          @Override
          public byte[] load(ImportPath importPath) {
            return "placeholder".getBytes(UTF_8);
          }

          @Override
          public String getName() {
            return "mem";
          }
        };
    Engine.Builder builder =
        new Engine.Builder(
                InlineConfigExtractor.of(
                    "import \"mem:///" + trackingClassName + "\"\n",
                    ImportPath.of("mem", Path.of("/inline.wstl"), Path.of("/")),
                    /* throwTranspilationException= */ true),
                ImmutableList.of(new Builtins()))
            .withDefaultLoaders(ImmutableSet.of(inMemoryLoader));

    ImportException ex = assertThrows(ImportException.class, builder::initialize);

    assertThat(ex).hasMessageThat().contains("No supporting parser found for");
    assertThat(defaultConfigCanParseInitialized.get()).isFalse();
  }

  @Test
  public void
      pluginAllowlist_nonClassLoaderImportNamedLikeDisallowedClass_doesNotInitializeClass() {
    String trackingClassName = AllowlistCanParseTrackingPlugin.class.getName();
    Loader inMemoryLoader =
        new Loader() {
          @Override
          public byte[] load(ImportPath importPath) {
            return "placeholder".getBytes(UTF_8);
          }

          @Override
          public String getName() {
            return "mem";
          }
        };
    BuiltinsConfig config =
        BuiltinsConfig.builder()
            .setImportablePluginAllowlist(ImmutableSet.of("com.example.AllowedPlugin"))
            .build();
    Engine.Builder builder =
        new Engine.Builder(
                InlineConfigExtractor.of(
                    "import \"mem:///" + trackingClassName + "\"\n",
                    ImportPath.of("mem", Path.of("/inline.wstl"), Path.of("/")),
                    /* throwTranspilationException= */ true),
                ImmutableList.of(new Builtins(config)))
            .withDefaultLoaders(ImmutableSet.of(inMemoryLoader));

    ImportException ex = assertThrows(ImportException.class, builder::initialize);

    assertThat(ex).hasMessageThat().contains("No supporting parser found for");
    assertThat(allowlistCanParseInitialized.get()).isFalse();
  }

  @Test
  public void defaultConfig_transformFileUri_throwsIllegalArgumentException() throws IOException {
    URI inputUri = URI.create("file:///tmp/input.json");
    try (Engine engine =
        new Engine.Builder(
                InlineConfigExtractor.of(
                    "$root;\n",
                    testResource("inline.wstl"),
                    /* throwTranspilationException= */ true),
                ImmutableList.of(new Builtins()))
            .initialize()
            .build()) {
      IllegalArgumentException ex =
          assertThrows(IllegalArgumentException.class, () -> engine.transform(inputUri));
      assertThat(ex).hasMessageThat().contains("Loader file for input");
    }
  }

  private abstract static class DisallowedClassImportTrackingPlugin implements Plugin {
    static {
      disallowedClassImportInitialized.set(true);
    }
  }

  private abstract static class DefaultConfigCanParseTrackingPlugin implements Plugin {
    static {
      defaultConfigCanParseInitialized.set(true);
    }
  }

  private abstract static class AllowlistCanParseTrackingPlugin implements Plugin {
    static {
      allowlistCanParseInitialized.set(true);
    }
  }

  private static ImportPath testResource(String name) {
    return ImportPath.of(
        ResourceLoader.TEST_LOADER,
        Path.of("/tests/builtinsconfig", name),
        Path.of("/tests/builtinsconfig/"));
  }

  private static void assertUnknownFunctionWithDefaultBuiltins(String resource, String function)
      throws IOException {
    try (Engine engine =
        new Engine.Builder(
                ExternalConfigExtractor.of(testResource(resource)),
                ImmutableList.of(new TestLoaderPlugin(), new Builtins()))
            .initialize()
            .build()) {
      NoMatchingOverloadsException ex =
          assertThrows(
              NoMatchingOverloadsException.class, () -> engine.transform(NullData.instance));
      assertThat(ex).hasMessageThat().contains("Unknown function " + function);
    }
  }
}
