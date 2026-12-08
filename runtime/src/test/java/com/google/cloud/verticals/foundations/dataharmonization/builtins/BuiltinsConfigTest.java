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
package com.google.cloud.verticals.foundations.dataharmonization.builtins;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.truth.Truth.assertThat;

import com.google.cloud.verticals.foundations.dataharmonization.function.CallableFunction;
import com.google.cloud.verticals.foundations.dataharmonization.function.java.JavaFunction;
import com.google.cloud.verticals.foundations.dataharmonization.imports.impl.FileLoader;
import com.google.cloud.verticals.foundations.dataharmonization.imports.impl.PluginClassLoader;
import com.google.cloud.verticals.foundations.dataharmonization.imports.impl.PluginClassParser;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Tests for Builtins interpretation of BuiltinsConfig. */
@RunWith(JUnit4.class)
public class BuiltinsConfigTest {

  @Test
  public void noFsFuncs_doesNotRegisterThem() {
    BuiltinsConfig config = BuiltinsConfig.builder().setAllowFsFuncs(false).build();
    Builtins builtins = new Builtins(config);

    List<JavaFunction> doNotWant =
        JavaFunction.ofPluginFunctionsInClass(FileFns.class, Builtins.PACKAGE_NAME);
    assertThat(doNotWant).isNotEmpty();

    List<CallableFunction> got = builtins.getFunctions();
    assertThat(got).containsNoneIn(doNotWant);
  }

  @Test
  public void allowFsFuncs_doesRegisterThem() {
    BuiltinsConfig config = BuiltinsConfig.builder().setAllowFsFuncs(true).build();
    Builtins builtins = new Builtins(config);

    List<JavaFunction> want =
        JavaFunction.ofPluginFunctionsInClass(FileFns.class, Builtins.PACKAGE_NAME);
    assertThat(want).isNotEmpty();

    List<CallableFunction> got = builtins.getFunctions();
    assertThat(got).containsAtLeastElementsIn(want);
  }

  @Test
  public void trustedDefaults_enablesFsAndPluginImports() {
    BuiltinsConfig config = BuiltinsConfig.trustedDefaults().build();

    assertThat(config.allowFsFuncs()).isTrue();
    assertThat(config.allowAllPluginImports()).isTrue();
  }

  @Test
  public void defaultConfig_failsClosed() {
    BuiltinsConfig config = BuiltinsConfig.builder().build();

    assertThat(config.allowFsFuncs()).isFalse();
    assertThat(config.allowAllPluginImports()).isFalse();
    assertThat(config.importablePluginAllowlist()).isEmpty();
  }

  @Test
  public void defaultBuiltins_doesNotRegisterFsFuncs() {
    List<JavaFunction> doNotWant =
        JavaFunction.ofPluginFunctionsInClass(FileFns.class, Builtins.PACKAGE_NAME);
    assertThat(doNotWant).isNotEmpty();

    assertThat(new Builtins().getFunctions()).containsNoneIn(doNotWant);
  }

  @Test
  public void defaultBuiltins_registersNoFileOrPluginClassLoaderOrParser() {
    Builtins builtins = new Builtins();

    assertThat(loaderClasses(builtins)).isEmpty();
    assertThat(parserClasses(builtins)).doesNotContain(PluginClassParser.class);
  }

  @Test
  public void allowFsFuncsFalse_withNonEmptyAllowlist_omitsFileLoaderButKeepsPluginClassLoader() {
    BuiltinsConfig config =
        BuiltinsConfig.builder()
            .setAllowFsFuncs(false)
            .setImportablePluginAllowlist(ImmutableSet.of("com.example.MyPlugin"))
            .build();
    Builtins builtins = new Builtins(config);

    assertThat(loaderClasses(builtins)).containsExactly(PluginClassLoader.class);
    assertThat(parserClasses(builtins)).contains(PluginClassParser.class);
  }

  @Test
  public void trustedDefaults_registersFileLoaderPluginClassLoaderAndFsFuncs() {
    Builtins builtins = new Builtins(BuiltinsConfig.trustedDefaults().build());

    assertThat(loaderClasses(builtins)).containsExactly(PluginClassLoader.class, FileLoader.class);
    assertThat(parserClasses(builtins)).contains(PluginClassParser.class);
    assertThat(builtins.getFunctions())
        .containsAtLeastElementsIn(
            JavaFunction.ofPluginFunctionsInClass(FileFns.class, Builtins.PACKAGE_NAME));
  }

  private static ImmutableList<Class<?>> loaderClasses(Builtins builtins) {
    return builtins.getLoaders().stream().map(Object::getClass).collect(toImmutableList());
  }

  private static ImmutableList<Class<?>> parserClasses(Builtins builtins) {
    return builtins.getParsers().stream().map(Object::getClass).collect(toImmutableList());
  }
}
