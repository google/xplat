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
package java.util

import javaemul.internal.InternalPreconditions.Companion.checkCriticalPositionIndexes
import javaemul.internal.InternalPreconditions.Companion.checkElementIndex
import javaemul.internal.InternalPreconditions.Companion.checkPositionIndex

internal open class SubList<E>(
  private val list: MutableList<E>,
  private val fromIndex: Int,
  toIndex: Int,
) : AbstractList<E>() {
  private val abstractList: AbstractList<E>? = list as? AbstractList<E>
  private var _size: Int = 0

  init {
    checkCriticalPositionIndexes(fromIndex, toIndex, list.size)
    this._size = toIndex - fromIndex
    this.modCount = wrappedModCount()
  }

  override fun add(index: Int, element: E) {
    checkForComodification()
    checkPositionIndex(index, _size)

    list.add(fromIndex + index, element)
    _size++
    modCount = wrappedModCount()
  }

  override fun get(index: Int): E {
    checkForComodification()
    checkElementIndex(index, _size)

    return list[fromIndex + index]
  }

  override fun removeAt(index: Int): E {
    checkForComodification()
    checkElementIndex(index, _size)

    val result = list.removeAt(fromIndex + index)
    _size--
    modCount = wrappedModCount()
    return result
  }

  override fun set(index: Int, element: E): E {
    checkForComodification()
    checkElementIndex(index, _size)

    return list.set(fromIndex + index, element)
  }

  override fun removeRange(fromIndex: Int, toIndex: Int) {
    checkForComodification()
    if (abstractList != null) {
      abstractList.removeRangeInternal(this.fromIndex + fromIndex, this.fromIndex + toIndex)
      _size -= toIndex - fromIndex
      modCount = wrappedModCount()
    } else {
      super.removeRange(fromIndex, toIndex)
    }
  }

  override val size: Int
    get() {
      checkForComodification()
      return _size
    }

  override fun iterator(): MutableIterator<E> {
    checkForComodification()
    return super.iterator()
  }

  override fun listIterator(index: Int): MutableListIterator<E> {
    checkForComodification()
    return super.listIterator(index)
  }

  private fun wrappedModCount(): Int = abstractList?.modCountInternal ?: 0

  private fun checkForComodification() {
    (abstractList as? SubList<*>)?.checkForComodification()
    if (wrappedModCount() != modCount) {
      throw ConcurrentModificationException()
    }
  }
}

internal class RandomAccessSubList<E>(list: MutableList<E>, fromIndex: Int, toIndex: Int) :
  SubList<E>(list, fromIndex, toIndex), RandomAccess
