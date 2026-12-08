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

import com.google.auto.value.AutoValue;
import com.google.cloud.verticals.foundations.dataharmonization.builtins.random.IdGenerator;
import com.google.cloud.verticals.foundations.dataharmonization.builtins.random.RandomUUIDGenerator;
import com.google.common.collect.ImmutableSet;
import java.io.Serializable;
import java.time.Clock;
import java.util.Set;

/** Configuration options for the default Whistle builtin functions. */
@AutoValue
public abstract class BuiltinsConfig implements Serializable {
  /**
   * Whether filesystem access is enabled/allowed. This controls the filesystem builtins ({@code
   * loadText}, {@code loadJson}, {@code fileExists}, {@code listFiles}) and {@code file://}
   * imports. False by default; see {@link #trustedDefaults()}.
   */
  public abstract boolean allowFsFuncs();

  /**
   * Whether any syntax issues in Whistle files being parsed by the Whistle Parser should throw a
   * TranspilationException when the file is being parsed and transpiled. True by default.
   */
  public abstract boolean throwWhistleParserTranspilationException();

  /** The Clock implementation to use. {@link Clock#systemUTC()} by default. */
  public abstract Clock clock();

  /**
   * IdGenerator implementation to use for GUID functions. {@link RandomUUIDGenerator} by default.
   */
  public abstract IdGenerator<String> idGenerator();

  /**
   * Sets an allowlist of class names of plugins that can be imported (through the {@link
   * com.google.cloud.verticals.foundations.dataharmonization.imports.impl.PluginClassParser}). If
   * this set is empty and {@link #allowAllPluginImports()} is false, no plugin classes can be
   * imported. Empty by default.
   */
  public abstract ImmutableSet<String> importablePluginAllowlist();

  /**
   * Whether any {@link com.google.cloud.verticals.foundations.dataharmonization.plugin.Plugin}
   * class on the classpath may be imported via {@code class://} imports, regardless of {@link
   * #importablePluginAllowlist()}. False by default; see {@link #trustedDefaults()}.
   */
  public abstract boolean allowAllPluginImports();

  /**
   * Returns a {@link Builder} with secure defaults: filesystem access and {@code class://} plugin
   * imports are disabled.
   */
  public static Builder builder() {
    return new AutoValue_BuiltinsConfig.Builder()
        .setAllowFsFuncs(false)
        .setAllowAllPluginImports(false)
        .setThrowWhistleParserTranspilationException(true)
        .setClock(Clock.systemUTC())
        .setImportablePluginAllowlist(ImmutableSet.of())
        .setIdGenerator(new RandomUUIDGenerator());
  }

  /**
   * Returns a {@link Builder} that enables filesystem functions, {@code file://} imports, and
   * {@code class://} imports of any plugin on the classpath.
   *
   * <p>Only use this for trusted, operator-authored Whistle configs (for example the CLI, the
   * language server, or tests). Never use it for configs that may come from untrusted users.
   */
  public static Builder trustedDefaults() {
    return builder().setAllowFsFuncs(true).setAllowAllPluginImports(true);
  }

  /** Builder for BuiltinsConfig. */
  @AutoValue.Builder
  public abstract static class Builder {
    public abstract Builder setAllowFsFuncs(boolean value);

    public abstract Builder setThrowWhistleParserTranspilationException(boolean value);

    public abstract Builder setClock(Clock value);

    public abstract Builder setIdGenerator(IdGenerator<String> value);

    public abstract Builder setImportablePluginAllowlist(Set<String> value);

    public abstract Builder setAllowAllPluginImports(boolean value);

    public abstract BuiltinsConfig build();
  }
}
