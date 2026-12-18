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
package com.google.j2kt.k2k

import com.google.j2kt.k2k.frontend.Frontend
import com.google.j2kt.k2k.model.CompilationUnit
import com.google.j2kt.k2k.model.Library
import com.google.j2kt.k2k.passes.FirTransformer
import com.google.j2kt.k2k.passes.RedundantPrimitiveConversionRemover
import com.google.j2kt.k2k.passes.UnnecessaryAssertionRemover
import com.google.j2kt.k2k.passes.UnnecessaryCastRemover
import java.io.File

object Cleaner {
  private val FIR_TRANSFORMERS: List<FirTransformer> =
    listOf(UnnecessaryAssertionRemover, UnnecessaryCastRemover, RedundantPrimitiveConversionRemover)

  fun clean(
    sources: List<File>,
    outputDir: File,
    classpath: List<File>,
    klibs: List<File>,
    kotlincOptions: List<String>,
    readableSourceMaps: Boolean,
  ) {
    // The output directory should always be created even if there are no sources.
    outputDir.mkdirs()
    if (sources.isEmpty()) return
    Frontend.parseLibrary(sources, classpath, kotlincOptions = kotlincOptions).use { library ->
      Frontend.resolveFir(library, klibs)
      for (unit in library.compilationUnits) {
        FirTransformer.run(unit, FIR_TRANSFORMERS)
      }
      library.writeOutputs(outputDir, readableSourceMaps)
    }
  }
}

private fun Library.writeOutputs(outputDir: File, readableSourceMaps: Boolean) {
  val outputFiles = mutableSetOf<File>()
  for (unit in compilationUnits) {
    val outputFile = File(outputDir, unit.packageRelativePath)
    require(outputFiles.add(outputFile)) {
      "Duplicate output path '${unit.packageRelativePath}' for ${unit.sourceFile}"
    }
    unit.writeOutputs(outputFile, readableSourceMaps)
  }
}

private fun CompilationUnit.writeOutputs(outputFile: File, readableSourceMaps: Boolean) {
  outputFile.writeOutput(ktFile.text)
  // Unmodified files have no transformation to map.
  // TODO(micapolos): Use the applied transformations to decide if a source map is needed.
  if (isModified) {
    File("${outputFile.path}.map").writeOutput(generateSourceMap())
    if (readableSourceMaps) {
      File("${outputFile.path}.mappings").writeOutput(generateReadableSourceMap())
    }
  }
}

private fun File.writeOutput(content: String) {
  parentFile?.mkdirs()
  writeText(content)
}
