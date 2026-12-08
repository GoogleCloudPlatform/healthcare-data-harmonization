/*
 * Copyright 2020 Google LLC.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.cloud.verticals.foundations.dataharmonization.imports.impl;

import static com.google.cloud.verticals.foundations.dataharmonization.imports.impl.ImportPathUtil.projectFile;
import static com.google.common.truth.Truth.assertThat;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.cloud.verticals.foundations.dataharmonization.function.CallableFunction;
import com.google.cloud.verticals.foundations.dataharmonization.function.context.MetaData;
import com.google.cloud.verticals.foundations.dataharmonization.function.context.Registries;
import com.google.cloud.verticals.foundations.dataharmonization.function.context.RuntimeContext;
import com.google.cloud.verticals.foundations.dataharmonization.imports.ImportProcessor;
import com.google.cloud.verticals.foundations.dataharmonization.imports.Loader;
import com.google.cloud.verticals.foundations.dataharmonization.imports.Parser;
import com.google.cloud.verticals.foundations.dataharmonization.plugin.Plugin;
import com.google.cloud.verticals.foundations.dataharmonization.registry.PackageRegistry;
import com.google.cloud.verticals.foundations.dataharmonization.registry.TestFunctionPackageRegistry;
import com.google.cloud.verticals.foundations.dataharmonization.target.Target.Constructor;
import com.google.cloud.verticals.foundations.dataharmonization.utils.RuntimeContextUtil;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Answers;
import org.mockito.Mockito;

/** Tests for ClassLoader. */
@RunWith(JUnit4.class)
public class PluginClassParserTest {

  /** Set if {@link TestTrackingPlugin} is ever initialized (e.g. via {@code Class.forName}). */
  private static final AtomicBoolean trackingPluginInitialized = new AtomicBoolean(false);

  private static final AtomicBoolean canParseDisallowedInitialized = new AtomicBoolean(false);
  private static final AtomicBoolean canParseAllowedInitialized = new AtomicBoolean(false);
  private static final AtomicBoolean nonPluginTrackingInitialized = new AtomicBoolean(false);

  @Test
  public void parse_validUrl_callsPluginLoad() throws IOException {
    String url = TestValidPlugin.class.getName();
    byte[] encoded = url.getBytes(UTF_8);

    RuntimeContext ctx = RuntimeContextUtil.mockRuntimeContextWithRegistry();
    PackageRegistry<CallableFunction> fnReg = mock(TestFunctionPackageRegistry.class);
    when(ctx.getRegistries().getFunctionRegistry(new TestValidPlugin().getPackageName()))
        .thenReturn(fnReg);

    new PluginClassParser(ImmutableSet.of(), /* allowAll= */ true)
        .parse(
            encoded,
            ctx.getRegistries(),
            ctx.getMetaData(),
            Mockito.mock(ImportProcessor.class, Answers.RETURNS_MOCKS),
            projectFile(url));

    // Slightly roundabout way of asserting that Plugin.load got called, as we can't mock static
    // methods.
    verify(fnReg).register("test", TestValidPlugin.testFn);
  }

  @Test
  public void parse_badConstructor_throws() throws IOException {
    String url = TestBadConstructorPlugin.class.getName();
    byte[] encoded = url.getBytes(UTF_8);
    assertThrows(
        IOException.class,
        () ->
            new PluginClassParser(ImmutableSet.of(), /* allowAll= */ true)
                .parse(
                    encoded,
                    mock(Registries.class),
                    mock(MetaData.class),
                    mock(ImportProcessor.class),
                    projectFile(url)));
  }

  @Test
  public void parse_badVisibility_throws() throws IOException {
    String url = TestBadVisibilityPlugin.class.getName();
    byte[] encoded = url.getBytes(UTF_8);
    assertThrows(
        IOException.class,
        () ->
            new PluginClassParser(ImmutableSet.of(), /* allowAll= */ true)
                .parse(
                    encoded,
                    mock(Registries.class),
                    mock(MetaData.class),
                    mock(ImportProcessor.class),
                    projectFile(url)));
  }

  @Test
  public void getName() {
    assertEquals(PluginClassParser.NAME, new PluginClassParser().getName());
  }

  @Test
  public void parse_noArgCtor_rejects() {
    IOException ex = assertRejectedWithoutLoading(new PluginClassParser());

    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.trustedDefaults()");
  }

  @Test
  public void parse_emptyAllowlist_rejects() {
    IOException ex = assertRejectedWithoutLoading(new PluginClassParser(ImmutableSet.of()));

    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.trustedDefaults()");
  }

  @Test
  public void parse_allowlisted_loads() throws IOException {
    String url = TestValidPlugin.class.getName();
    RuntimeContext ctx = RuntimeContextUtil.mockRuntimeContextWithRegistry();
    PackageRegistry<CallableFunction> fnReg = mock(TestFunctionPackageRegistry.class);
    when(ctx.getRegistries().getFunctionRegistry(new TestValidPlugin().getPackageName()))
        .thenReturn(fnReg);

    new PluginClassParser(ImmutableSet.of(url))
        .parse(
            url.getBytes(UTF_8),
            ctx.getRegistries(),
            ctx.getMetaData(),
            Mockito.mock(ImportProcessor.class, Answers.RETURNS_MOCKS),
            projectFile(url));

    verify(fnReg).register("test", TestValidPlugin.testFn);
  }

  @Test
  public void parse_notAllowlisted_rejectsWithActionableMessage() {
    IOException ex =
        assertRejectedWithoutLoading(
            new PluginClassParser(ImmutableSet.of("com.example.Other"), /* allowAll= */ false));

    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.importablePluginAllowlist");
    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.trustedDefaults()");
    assertThat(ex).hasMessageThat().contains("Known plugins:\n  com.example.Other");
  }

  @Test
  public void parse_nonPluginClass_rejectsWithoutInitializingClass() {
    String url = NonPluginTrackingClass.class.getName();
    PluginClassParser parser = new PluginClassParser(ImmutableSet.of(), /* allowAll= */ true);
    Registries registries = mock(Registries.class);
    MetaData metaData = mock(MetaData.class);
    ImportProcessor processor = mock(ImportProcessor.class);

    IOException ex =
        assertThrows(
            IOException.class,
            () ->
                parser.parse(
                    url.getBytes(UTF_8), registries, metaData, processor, projectFile(url)));

    assertThat(ex).hasMessageThat().contains("does not implement");
    assertThat(nonPluginTrackingInitialized.get()).isFalse();
    verifyNoInteractions(registries);
  }

  @Test
  public void canParse_noArgCtor_returnsFalseWithoutInitializingClass() {
    String url = CanParseDisallowedTrackingPlugin.class.getName();

    assertThat(new PluginClassParser().canParse(projectFile(url))).isFalse();
    assertThat(canParseDisallowedInitialized.get()).isFalse();
  }

  @Test
  public void canParse_notAllowlisted_returnsFalseWithoutInitializingClass() {
    String url = CanParseDisallowedTrackingPlugin.class.getName();

    assertThat(
            new PluginClassParser(ImmutableSet.of("com.example.Other")).canParse(projectFile(url)))
        .isFalse();
    assertThat(canParseDisallowedInitialized.get()).isFalse();
  }

  @Test
  public void canParse_allowlisted_returnsTrueWithoutInitializingClass() {
    String url = CanParseAllowedTrackingPlugin.class.getName();

    assertThat(new PluginClassParser(ImmutableSet.of(url)).canParse(projectFile(url))).isTrue();
    assertThat(canParseAllowedInitialized.get()).isFalse();
  }

  @Test
  public void canParse_allowAll_returnsTrueWithoutInitializingClass() {
    String url = CanParseAllowedTrackingPlugin.class.getName();

    assertThat(
            new PluginClassParser(ImmutableSet.of(), /* allowAll= */ true)
                .canParse(projectFile(url)))
        .isTrue();
    assertThat(canParseAllowedInitialized.get()).isFalse();
  }

  /**
   * Asserts that {@code parser} rejects {@link TestTrackingPlugin} before the class is loaded or
   * initialized.
   */
  private static IOException assertRejectedWithoutLoading(PluginClassParser parser) {
    String url = TestTrackingPlugin.class.getName();
    Registries registries = mock(Registries.class);

    IOException ex =
        assertThrows(
            IOException.class,
            () ->
                parser.parse(
                    url.getBytes(UTF_8),
                    registries,
                    mock(MetaData.class),
                    mock(ImportProcessor.class),
                    projectFile(url)));

    assertThat(ex).hasMessageThat().contains("Plugin class " + url + " is not allowed.");
    assertThat(trackingPluginInitialized.get()).isFalse();
    verifyNoInteractions(registries);
    return ex;
  }

  private static final class NonPluginTrackingClass {
    static {
      nonPluginTrackingInitialized.set(true);
    }
  }

  private abstract static class CanParseDisallowedTrackingPlugin implements Plugin {
    static {
      canParseDisallowedInitialized.set(true);
    }
  }

  private abstract static class CanParseAllowedTrackingPlugin implements Plugin {
    static {
      canParseAllowedInitialized.set(true);
    }
  }

  /** Test Plugin class that records whether it has been initialized. */
  public static class TestTrackingPlugin implements Plugin {
    static {
      trackingPluginInitialized.set(true);
    }

    @Override
    public List<Loader> getLoaders() {
      return ImmutableList.of();
    }

    @Override
    public List<Parser> getParsers() {
      return ImmutableList.of();
    }

    @Override
    public String getPackageName() {
      return "tracking";
    }

    @Override
    public List<CallableFunction> getFunctions() {
      return ImmutableList.of();
    }

    @Override
    public List<Constructor> getTargets() {
      return ImmutableList.of();
    }
  }

  /** Test Plugin class that has the wrong visibility (non-public). */
  private static class TestBadVisibilityPlugin implements Plugin {

    @Override
    public List<Loader> getLoaders() {
      return ImmutableList.of();
    }

    @Override
    public List<Parser> getParsers() {
      return ImmutableList.of();
    }

    @Override
    public String getPackageName() {
      return "test";
    }

    @Override
    public List<CallableFunction> getFunctions() {
      return ImmutableList.of();
    }

    @Override
    public List<Constructor> getTargets() {
      return ImmutableList.of();
    }
  }

  /** Test Plugin class that has a constructor with too many arguments. */
  public static class TestBadConstructorPlugin implements Plugin {

    public TestBadConstructorPlugin(String foo) {}

    @Override
    public List<Loader> getLoaders() {
      return ImmutableList.of();
    }

    @Override
    public List<Parser> getParsers() {
      return ImmutableList.of();
    }

    @Override
    public String getPackageName() {
      return "test";
    }

    @Override
    public List<CallableFunction> getFunctions() {
      return ImmutableList.of();
    }

    @Override
    public List<Constructor> getTargets() {
      return ImmutableList.of();
    }
  }

  /** Test Plugin class that is valid. */
  public static class TestValidPlugin implements Plugin {

    public static final CallableFunction testFn;

    static {
      testFn = mock(CallableFunction.class);
      when(testFn.getName()).thenReturn("myFunc");
    }

    @Override
    public List<Loader> getLoaders() {
      return ImmutableList.of();
    }

    @Override
    public List<Parser> getParsers() {
      return ImmutableList.of();
    }

    @Override
    public String getPackageName() {
      return "test";
    }

    @Override
    public List<CallableFunction> getFunctions() {
      return Collections.singletonList(testFn);
    }

    @Override
    public List<Constructor> getTargets() {
      return ImmutableList.of();
    }
  }
}
