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
package com.google.j2kt.k2k.passes

import com.google.j2kt.k2k.model.CompilationUnit
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.psi
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid

/**
 * Semantic transformer executed on each [FirElement] in bottom-up (post-order) traversal so child
 * elements are transformed before their parent.
 */
fun interface FirTransformer {
  /** Inspects [element] and optionally mutates the underlying PSI via [Context.unit]. */
  fun transform(context: Context, element: FirElement)

  class Context(val file: FirFile, val unit: CompilationUnit) {
    private val ancestorStack = ArrayDeque<FirElement>()

    val session: FirSession
      get() = file.moduleData.session

    /** Enclosing [FirElement]s from [file] down to the immediate parent of the current element. */
    val ancestors: List<FirElement>
      get() = ancestorStack

    internal fun enter(element: FirElement) {
      ancestorStack.addLast(element)
    }

    internal fun exit() {
      ancestorStack.removeLast()
    }
  }

  companion object {
    fun run(unit: CompilationUnit, transformers: List<FirTransformer>) {
      val firFile = unit.firFile ?: return
      val context = Context(firFile, unit)
      firFile.accept(
        object : FirVisitorVoid() {
          override fun visitElement(element: FirElement) {
            context.enter(element)
            try {
              element.acceptChildren(this)
            } finally {
              context.exit()
            }
            val psi = element.psi
            for (transformer in transformers) {
              if (psi != null && !unit.isLive(psi)) break
              transformer.transform(context, element)
            }
          }
        }
      )
    }
  }
}
