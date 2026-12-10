/*
 * Copyright 2026 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package com.google.j2kt.k2k.cli

import com.google.j2cl.common.CommandLineParser
import com.google.j2cl.common.bazel.BazelWorker
import com.google.j2kt.k2k.Cleaner
import java.nio.file.Path
import org.kohsuke.args4j.Argument
import org.kohsuke.args4j.Option

internal class BazelCleaner : BazelWorker() {
  @Argument(metaVar = "<source files>") var sources: MutableList<Path> = mutableListOf()

  @Option(name = "-output", required = true, metaVar = "<path>") lateinit var output: Path

  @Option(
    name = "-classpath",
    metaVar = "<path>",
    handler = CommandLineParser.MultiPathOptionHandler::class,
  )
  var classpath: MutableList<Path> = mutableListOf()

  @Option(
    name = "-klibs",
    metaVar = "<path>",
    handler = CommandLineParser.MultiPathOptionHandler::class,
  )
  var klibs: MutableList<Path> = mutableListOf()

  @Option(name = "-kotlincOptions", metaVar = "<option>")
  var kotlincOptions: MutableList<String> = mutableListOf()

  @Option(name = "-readablesourcemaps") var readableSourceMaps: Boolean = false

  override fun run() {
    Cleaner.clean(
      sources = sources.map(Path::toFile),
      outputDir = output.toFile(),
      classpath = classpath.map(Path::toFile),
      klibs = klibs.map(Path::toFile),
      kotlincOptions = kotlincOptions,
      readableSourceMaps = readableSourceMaps,
    )
  }

  companion object {
    @JvmStatic
    fun main(args: Array<String>) {
      BazelWorker.start(args, ::BazelCleaner)
    }
  }
}
