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

import static com.google.common.truth.Truth.assertThat;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import com.google.cloud.verticals.foundations.dataharmonization.imports.ImportPath;
import com.google.cloud.verticals.foundations.dataharmonization.plugin.Plugin;
import com.google.common.collect.ImmutableSet;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Tests for ClassLoader. */
@RunWith(JUnit4.class)
public class PluginClassLoaderTest {

  private static final AtomicBoolean noArgCtorTrackingInitialized = new AtomicBoolean(false);
  private static final AtomicBoolean notAllowlistedTrackingInitialized = new AtomicBoolean(false);
  private static final AtomicBoolean allowlistedTrackingInitialized = new AtomicBoolean(false);

  @Test
  public void load_validUrl_encodesIt() throws IOException {
    String url = TestPlugin.class.getName();
    byte[] encoded =
        new PluginClassLoader(ImmutableSet.of(), /* allowAll= */ true)
            .load(ImportPathUtil.projectFile(url));
    assertEquals(url, new String(encoded, UTF_8));
  }

  @Test
  public void load_invalidUrl_throws() {
    PluginClassLoader loader = new PluginClassLoader(ImmutableSet.of(), /* allowAll= */ true);
    ImportPath path = ImportPathUtil.projectFile("foo");
    assertThrows(IOException.class, () -> loader.load(path));
  }

  @Test
  public void load_nonPluginClassUrl_throws() {
    PluginClassLoader loader = new PluginClassLoader(ImmutableSet.of(), /* allowAll= */ true);
    ImportPath path = ImportPathUtil.projectFile(PluginClassLoaderTest.class.getName());
    assertThrows(IOException.class, () -> loader.load(path));
  }

  @Test
  public void load_noArgCtor_rejectsWithoutInitializingClass() {
    String url = NoArgCtorTrackingPlugin.class.getName();
    PluginClassLoader loader = new PluginClassLoader();
    ImportPath path = ImportPathUtil.projectFile(url);

    IOException ex = assertThrows(IOException.class, () -> loader.load(path));

    assertThat(ex).hasMessageThat().contains("Plugin class " + url + " is not allowed.");
    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.trustedDefaults()");
    assertThat(noArgCtorTrackingInitialized.get()).isFalse();
  }

  @Test
  public void load_notAllowlisted_rejectsWithoutInitializingClass() {
    String url = NotAllowlistedTrackingPlugin.class.getName();
    PluginClassLoader loader = new PluginClassLoader(ImmutableSet.of("com.example.Other"));
    ImportPath path = ImportPathUtil.projectFile(url);

    IOException ex = assertThrows(IOException.class, () -> loader.load(path));

    assertThat(ex).hasMessageThat().contains("Plugin class " + url + " is not allowed.");
    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.importablePluginAllowlist");
    assertThat(ex).hasMessageThat().contains("BuiltinsConfig.trustedDefaults()");
    assertThat(ex).hasMessageThat().contains("Known plugins:\n  com.example.Other");
    assertThat(notAllowlistedTrackingInitialized.get()).isFalse();
  }

  @Test
  public void load_allowlisted_encodesWithoutInitializingClass() throws IOException {
    String url = AllowlistedTrackingPlugin.class.getName();
    PluginClassLoader loader = new PluginClassLoader(ImmutableSet.of(url));

    byte[] encoded = loader.load(ImportPathUtil.projectFile(url));

    assertThat(new String(encoded, UTF_8)).isEqualTo(url);
    assertThat(allowlistedTrackingInitialized.get()).isFalse();
  }

  @Test
  public void getName() {
    assertEquals(PluginClassLoader.NAME, new PluginClassLoader().getName());
  }

  private abstract static class TestPlugin implements Plugin {}

  private abstract static class NoArgCtorTrackingPlugin implements Plugin {
    static {
      noArgCtorTrackingInitialized.set(true);
    }
  }

  private abstract static class NotAllowlistedTrackingPlugin implements Plugin {
    static {
      notAllowlistedTrackingInitialized.set(true);
    }
  }

  private abstract static class AllowlistedTrackingPlugin implements Plugin {
    static {
      allowlistedTrackingInitialized.set(true);
    }
  }
}
