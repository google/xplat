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

import com.google.common.truth.Truth.assertThat
import com.google.devtools.build.lib.worker.WorkerProtocol.WorkRequest
import com.google.devtools.build.lib.worker.WorkerProtocol.WorkResponse
import com.google.j2cl.common.CommandLineParser
import java.io.File
import java.io.PrintStream
import java.nio.channels.Channels
import java.nio.channels.Pipe
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BazelCleanerTest {
  @get:Rule val tempFolder = TemporaryFolder()

  @Test
  fun commandLineParser_resolvesPathsRelativeToSandboxDir() {
    val sandbox = tempFolder.newFolder("sandbox")
    val worker = BazelCleaner()
    val parser = CommandLineParser(worker, sandbox.toPath())

    parser.parseArgument(
      listOf(
        "-output",
        "out",
        "-classpath",
        "a.jar${File.pathSeparator}b.jar",
        "-klibs",
        "x.klib${File.pathSeparator}y.klib",
        "-kotlincOptions",
        "-Xopt-in=foo.Bar",
        "-readablesourcemaps",
        "src/Foo.kt",
      )
    )

    assertThat(worker.output).isEqualTo(sandbox.toPath().resolve("out"))
    assertThat(worker.classpath)
      .containsExactly(sandbox.toPath().resolve("a.jar"), sandbox.toPath().resolve("b.jar"))
      .inOrder()
    assertThat(worker.klibs)
      .containsExactly(sandbox.toPath().resolve("x.klib"), sandbox.toPath().resolve("y.klib"))
      .inOrder()
    assertThat(worker.kotlincOptions).containsExactly("-Xopt-in=foo.Bar")
    assertThat(worker.readableSourceMaps).isTrue()
    assertThat(worker.sources).containsExactly(sandbox.toPath().resolve("src/Foo.kt"))
  }

  @Test
  fun commandLineParser_defaultsOptionalOptions() {
    val sandbox = tempFolder.newFolder("sandbox")
    val worker = BazelCleaner()
    val parser = CommandLineParser(worker, sandbox.toPath())

    parser.parseArgument(listOf("-output", "out"))

    assertThat(worker.output).isEqualTo(sandbox.toPath().resolve("out"))
    assertThat(worker.sources).isEmpty()
    assertThat(worker.classpath).isEmpty()
    assertThat(worker.klibs).isEmpty()
    assertThat(worker.kotlincOptions).isEmpty()
    assertThat(worker.readableSourceMaps).isFalse()
  }

  @Test
  fun persistentWorker_cleansSequentialRequestsInSandboxDir() {
    val sandbox1 = tempFolder.newFolder("sandbox1")
    File(sandbox1, "src/Foo.kt").apply {
      parentFile.mkdirs()
      writeText("class Foo\n")
    }
    val sandbox2 = tempFolder.newFolder("sandbox2")
    File(sandbox2, "src/Bar.kt").apply {
      parentFile.mkdirs()
      writeText("class Bar\n")
    }

    val responses =
      sendWorkRequests(
        WorkRequest.newBuilder()
          .setSandboxDir(sandbox1.path)
          .addAllArguments(listOf("-output", "out", "src/Foo.kt"))
          .build(),
        WorkRequest.newBuilder()
          .setSandboxDir(sandbox2.path)
          .addAllArguments(listOf("-output", "out", "src/Bar.kt"))
          .build(),
      )

    assertThat(responses.map { it.exitCode }).containsExactly(0, 0)
    assertThat(responses.map { it.output }).containsExactly("", "")
    assertThat(File(sandbox1, "out/Foo.kt").readText()).isEqualTo("class Foo\n")
    assertThat(File(sandbox2, "out/Bar.kt").readText()).isEqualTo("class Bar\n")
  }

  @Test
  fun persistentWorker_handlesEmptySources() {
    val sandbox = tempFolder.newFolder("sandbox")

    val response =
      sendWorkRequests(
          WorkRequest.newBuilder()
            .setSandboxDir(sandbox.path)
            .addAllArguments(listOf("-output", "out"))
            .build()
        )
        .single()

    assertThat(response.exitCode).isEqualTo(0)
    assertThat(File(sandbox, "out").isDirectory).isTrue()
  }

  private fun sendWorkRequests(vararg requests: WorkRequest): List<WorkResponse> {
    val originalIn = System.`in`
    val originalOut = System.out

    val requestPipe = Pipe.open()
    val requestOut = Channels.newOutputStream(requestPipe.sink())
    val requestIn = Channels.newInputStream(requestPipe.source())
    val responsePipe = Pipe.open()
    val responseIn = Channels.newInputStream(responsePipe.source())
    val responseOut = Channels.newOutputStream(responsePipe.sink())

    var workerFailure: Throwable? = null
    val workerThread = Thread {
      try {
        BazelCleaner.main(arrayOf("--persistent_worker"))
      } catch (t: Throwable) {
        workerFailure = t
      } finally {
        responseOut.close()
      }
    }
    try {
      System.setIn(requestIn)
      System.setOut(PrintStream(responseOut, /* autoFlush= */ true))
      workerThread.start()
      return requests.map { request ->
        request.writeDelimitedTo(requestOut)
        requestOut.flush()
        checkNotNull(WorkResponse.parseDelimitedFrom(responseIn))
      }
    } finally {
      requestOut.close()
      workerThread.join(10_000)
      System.setIn(originalIn)
      System.setOut(originalOut)
      responseOut.close()
      responseIn.close()
      requestIn.close()
      assertThat(workerThread.isAlive).isFalse()
      assertThat(workerFailure).isNull()
    }
  }
}
