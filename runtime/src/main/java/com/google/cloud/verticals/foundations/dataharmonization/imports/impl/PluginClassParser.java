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

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.stream.Collectors.joining;

import com.google.cloud.verticals.foundations.dataharmonization.function.context.MetaData;
import com.google.cloud.verticals.foundations.dataharmonization.function.context.Registries;
import com.google.cloud.verticals.foundations.dataharmonization.imports.ImportPath;
import com.google.cloud.verticals.foundations.dataharmonization.imports.ImportProcessor;
import com.google.cloud.verticals.foundations.dataharmonization.imports.Parser;
import com.google.cloud.verticals.foundations.dataharmonization.plugin.Plugin;
import com.google.common.collect.ImmutableSet;
import java.io.IOException;
import java.util.Set;

/**
 * Loads and initializes a {@link Plugin}. The input bytes should be an encoding of the string,
 * representing the name. For example,
 * "com.google.cloud.verticals.foundations.dataharmonization.plugin.MyPlugin".
 */
public class PluginClassParser implements Parser {
  public static final String NAME = "class";

  private final ImmutableSet<String> allowlist;
  private final boolean allowAll;

  /** Creates a parser that rejects all plugin classes. */
  public PluginClassParser() {
    this(ImmutableSet.of());
  }

  /** Creates a parser that only accepts plugin classes in the given allowlist. */
  public PluginClassParser(Set<String> allowlist) {
    this(allowlist, /* allowAll= */ false);
  }

  /**
   * @param allowlist class names of plugins that may be imported.
   * @param allowAll if true, any {@link Plugin} class on the classpath may be imported, regardless
   *     of {@code allowlist}.
   */
  public PluginClassParser(Set<String> allowlist, boolean allowAll) {
    this.allowlist = ImmutableSet.copyOf(allowlist);
    this.allowAll = allowAll;
  }

  static void checkAllowed(String name, ImmutableSet<String> allowlist, boolean allowAll)
      throws IOException {
    if (!allowAll && !allowlist.contains(name)) {
      throw new IOException(
          String.format(
              "Plugin class %s is not allowed. To permit it, add it to"
                  + " BuiltinsConfig.importablePluginAllowlist or use"
                  + " BuiltinsConfig.trustedDefaults() for trusted configs. Known plugins:\n  %s",
              name, allowlist.stream().sorted().collect(joining("\n  "))));
    }
  }

  @Override
  public void parse(
      byte[] data,
      Registries registries,
      MetaData metaData,
      ImportProcessor processor,
      ImportPath iPath)
      throws IOException {
    String name = new String(data, UTF_8);
    checkAllowed(name, allowlist, allowAll);

    try {
      Class<?> rawClass =
          Class.forName(name, /* initialize= */ false, PluginClassParser.class.getClassLoader());
      if (!Plugin.class.isAssignableFrom(rawClass)) {
        throw new IOException(
            String.format("Class %s does not implement %s.", name, Plugin.class.getName()));
      }
      Class<? extends Plugin> clazz = rawClass.asSubclass(Plugin.class);
      Plugin plugin = clazz.getDeclaredConstructor().newInstance();
      Plugin.load(plugin, registries, metaData);
    } catch (ClassNotFoundException e) {
      throw new IOException(
          String.format("Class not found: %s. Make sure it is in the current classpath.", name), e);
    } catch (ReflectiveOperationException e) {
      throw new IOException(String.format("Cannot instantiate plugin class %s.", name), e);
    }
  }

  @Override
  public boolean canParse(ImportPath path) {
    String name = path.getFileName();
    if (!allowAll && !allowlist.contains(name)) {
      return false;
    }
    try {
      return Plugin.class.isAssignableFrom(
          Class.forName(name, /* initialize= */ false, PluginClassParser.class.getClassLoader()));
    } catch (Exception | LinkageError e) {
      return false;
    }
  }

  @Override
  public String getName() {
    return NAME;
  }
}
