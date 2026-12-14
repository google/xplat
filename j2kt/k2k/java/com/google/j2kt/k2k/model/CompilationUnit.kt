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
package com.google.j2kt.k2k.model

import com.google.debugging.sourcemap.SourceMapGeneratorV3
import com.intellij.lang.ASTNode
import com.intellij.psi.PsiElement
import com.intellij.psi.impl.source.tree.TreeElement
import com.intellij.psi.impl.source.tree.TreeUtil
import java.io.File
import java.util.IdentityHashMap
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.psiUtil.isAncestor

/**
 * A compilation unit consisting of a Kotlin file with in-place AST editing and pre-cleanup source
 * map tracking.
 */
class CompilationUnit(
  val sourceFile: File,
  val ktFile: KtFile,
  captureOriginalText: Boolean = false,
  var firFile: FirFile? = null,
) {
  /** Package-relative path of the file, matching J2KT's output layout (e.g. `foo/bar/Baz.kt`). */
  val packageRelativePath: String =
    (ktFile.packageFqName.pathSegments().map { it.asString() } + sourceFile.name).joinToString("/")

  private val originalText: String? = if (captureOriginalText) ktFile.text else null
  private val trackedNodes: List<TrackedSourceNode> = captureOriginalSourcePositions(ktFile)
  private val replacements = IdentityHashMap<ASTNode, ASTNode>()

  /** Whether [ktFile] has been mutated through this unit's AST editing operations. */
  var isModified: Boolean = false
    private set

  /** Returns whether [element] is currently attached to [ktFile]. */
  fun isLive(element: PsiElement): Boolean = element.node?.let(::isLive) == true

  /**
   * Replaces [target] (which must belong to [ktFile]) with [replacement] in place using move
   * semantics, preserving [ASTNode] and [com.intellij.psi.PsiElement] identity for retained nodes.
   *
   * [replacement] must either be a descendant of [target] or not currently attached to [ktFile]
   * (e.g. a newly created expression from [org.jetbrains.kotlin.psi.KtPsiFactory]).
   */
  fun replace(target: KtExpression, replacement: KtExpression) {
    val targetNode = target.requireTreeElement()
    require(isLive(targetNode)) { "Element does not belong to $sourceFile: $target" }
    if (target === replacement) return
    val replacementNode = replacement.requireTreeElement()
    require(target.isAncestor(replacement, strict = true) || !isLive(replacementNode)) {
      "Replacement must be detached or a descendant of target in $sourceFile: $replacement"
    }
    // Detach replacementNode alone so rawReplaceWithList does not move its following siblings.
    replacementNode.rawRemove()
    targetNode.rawReplaceWithList(replacementNode)
    replacementNode.clearCaches()
    replacements[targetNode] = replacementNode
    isModified = true
  }

  /** Generates a standalone SourceMap V3 JSON mapping original positions to the current AST. */
  fun generateSourceMap(): String {
    val generator = SourceMapGeneratorV3()
    for (mapping in resolveMappings()) {
      generator.addMapping(
        sourceFile.name,
        mapping.original.name,
        mapping.original.start,
        mapping.start,
        mapping.end,
      )
    }
    return buildString { generator.appendTo(this, sourceFile.name) }
  }

  /** Generates J2CL-style human-readable `.kt.mappings` from original to current AST spans. */
  fun generateReadableSourceMap(): String =
    ReadableSourceMaps.generate(
      checkNotNull(originalText) { "Original text was not captured for $sourceFile" },
      ktFile.text,
      resolveMappings(),
    )

  internal fun resolveNode(node: ASTNode): ASTNode? =
    generateSequence(node) { replacements[it] }.take(replacements.size + 1).firstOrNull(::isLive)

  private fun resolveMappings(): List<SourceMapping> =
    resolveSourceMappings(ktFile, trackedNodes, ::resolveNode)

  private fun isLive(node: ASTNode): Boolean = TreeUtil.getFileElement(node) === ktFile.node
}

private fun PsiElement.requireTreeElement(): TreeElement =
  requireNotNull(node as? TreeElement) { "Expected TreeElement AST node for $this" }
