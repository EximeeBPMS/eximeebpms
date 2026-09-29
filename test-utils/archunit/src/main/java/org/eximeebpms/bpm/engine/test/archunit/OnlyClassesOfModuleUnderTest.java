/*
 * Copyright EximeeBPMS contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.eximeebpms.bpm.engine.test.archunit;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.Location;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Restricts an ArchUnit analysis to the classes of the module currently being built.
 *
 * <p>Without this, {@code @AnalyzeClasses} takes everything on the classpath, so a module is
 * judged on its dependencies' classes as well as its own. That is not only unfair, it is
 * unstable: {@code DoNotIncludeJars} drops a dependency that arrives as a jar but keeps one
 * that arrives as a {@code target/classes} directory, and which of the two happens is decided
 * by how Maven was invoked. {@code mvn install} packages each module before its dependents
 * build, so dependencies are jars and are skipped; {@code mvn test -am} never reaches the
 * package phase, so they are directories and are scanned. The same rule then passes in CI and
 * fails on a developer's machine, over classes the module does not own.
 *
 * <p>Maven runs each module's tests with the working directory set to that module, so its own
 * output directory is the one anchor available without configuration.
 */
public class OnlyClassesOfModuleUnderTest implements ImportOption {

  private static final String MODULE_OUTPUT = moduleOutputUri();

  @Override
  public boolean includes(Location location) {
    return location.contains(MODULE_OUTPUT);
  }

  private static String moduleOutputUri() {
    String baseDir = System.getProperty("basedir", System.getProperty("user.dir"));
    Path classes = Paths.get(baseDir, "target", "classes").toAbsolutePath();
    // The plain path, not toUri(): Location holds a URI whose file form varies between
    // `file:/x` and `file:///x` depending on how it was built, and a URI-to-URI comparison
    // silently matches nothing when the two disagree. The path itself appears verbatim in
    // either form. Separators are normalised because a URI always uses forward slashes.
    return classes.toString().replace('\\', '/');
  }
}
