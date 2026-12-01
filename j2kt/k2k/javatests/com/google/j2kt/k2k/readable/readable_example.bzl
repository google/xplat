"""readable_example build macro for K2K Kotlin cleaner."""

load("//third_party/bazel_rules/rules_shell/shell:sh_test.bzl", "sh_test")
load("//third_party/java_src/xplat/j2kt/k2k/java/com/google/j2kt/k2k:k2k.bzl", "k2k_clean")
load("//tools/build_defs/build_test:build_test.bzl", "build_test")
load("//tools/build_defs/kotlin:rules.bzl", "kt_jvm_library")

def readable_example(
        srcs,
        deps = [],
        generate_readable_source_maps = False,
        name = "readable"):
    """Cleans Kotlin sources and verifies readable golden outputs and compilability.

    Args:
      srcs: The Kotlin source files to clean.
      deps: Dependencies required to compile the Kotlin sources.
      generate_readable_source_maps: Whether to include readable .kt.mappings files in the golden check.
      name: Base name for the generated library target.
    """
    k2k_clean(
        name = "cleaned",
        srcs = srcs,
        deps = deps,
        readable_source_maps = generate_readable_source_maps,
    )

    _golden_output(
        testonly = 1,
        name = "readable_golden",
        target = ":cleaned",
    )

    sh_test(
        name = "readable_golden_test",
        srcs = ["//third_party/java_src/xplat/j2kt/k2k/javatests/com/google/j2kt/k2k/readable:diff_check"],
        data = native.glob(["output/**"]) + [":readable_golden"],
        args = [
            '"%s/output"' % native.package_name(),
            '"$(rootpath :readable_golden)"',
        ],
        tags = ["j2kt", "golden"],
    )

    native.filegroup(
        name = "cleaned_kt",
        srcs = [":cleaned"],
        output_group = "kt",
    )

    kt_jvm_library(
        name = name,
        common_srcs = [":cleaned_kt"],
        deps = deps + ["//third_party/java_src/xplat/j2kt/jre/java:jre-j2kt-jvm"],
        tags = ["manual"],
    )

    build_test(
        name = name + "_build_test",
        targets = [":" + name],
        tags = ["j2kt"],
    )

def _golden_output_impl(ctx):
    kt_dir = ctx.file.target
    output = ctx.actions.declare_directory(ctx.label.name)
    readable_name = ctx.label.package.rsplit("/", 1)[-1]
    args = ctx.actions.args()
    args.add(kt_dir.path)
    args.add(output.path)
    args.add(readable_name)
    ctx.actions.run_shell(
        inputs = [kt_dir],
        outputs = [output],
        arguments = [args],
        mnemonic = "K2kGoldenOutputCopy",
        command = """
            set -euo pipefail
            out="$(pwd)/$2"
            readable_name="$3"
            mkdir -p -- "$out"
            cd -- "$1"
            while IFS= read -r -d "" f; do
                f="${f#./}"
                # Normalize the path relative to readable_name to avoid extra dirs,
                # matching J2CL's readable_example.bzl.
                rel="${f#"$readable_name/"}"
                if [ -e "$out/$rel.txt" ]; then
                    echo "Duplicate golden output path: $rel.txt" >&2
                    exit 1
                fi
                mkdir -p -- "$out/$(dirname -- "$rel")"
                cp -f -- "$f" "$out/$rel.txt"
            done < <(find -L . -type f ! -name '*.map' -print0)
        """,
    )
    return [DefaultInfo(files = depset([output]), runfiles = ctx.runfiles([output]))]

_golden_output = rule(
    implementation = _golden_output_impl,
    doc = "Copies cleaned K2K outputs into a golden directory artifact with .txt suffix.",
    attrs = {
        "target": attr.label(
            allow_single_file = True,
            mandatory = True,
        ),
    },
)
