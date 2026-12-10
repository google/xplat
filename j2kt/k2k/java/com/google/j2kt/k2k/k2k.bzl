"""Build rules for running K2K Kotlin cleaner."""

load("//third_party/bazel_rules/rules_java/java/common:java_info.bzl", "JavaInfo")

# Copied from _derive_module_name in //third_party/bazel_rules/rules_kotlin/kotlin/common.bzl
# to match rules_kotlin's module naming without depending on its internal helper.
def _derive_module_name(ctx):
    return "_".join([p for p in [ctx.label.package, ctx.label.name] if p]).replace("/", ".")

def _kt_src_path(file):
    return file.path if file.extension == "kt" else None

def k2k_clean_action(
        ctx,
        cleaner,
        srcs,
        output_dir,
        classpath = depset(),
        klibs = depset(),
        kotlincopts = [],
        readable_source_maps = False):
    """Registers the action that runs the K2K cleaner.

    Args:
      ctx: The rule context.
      cleaner: The K2K cleaner executable.
      srcs: The files and tree artifacts containing the Kotlin sources to clean. Only the `.kt`
        files are cleaned.
      output_dir: The tree artifact receiving the Kotlin sources and the source maps of the ones
        modified by the cleaner.
      classpath: A depset of the jars the Kotlin sources are resolved against.
      klibs: A depset of the klibs the Kotlin sources are resolved against.
      kotlincopts: The kotlinc options used to resolve the Kotlin sources.
      readable_source_maps: Whether to also generate human-readable `.kt.mappings` files.
    """
    args = ctx.actions.args()
    args.use_param_file("@%s", use_always = True)
    args.set_param_file_format("multiline")
    args.add_all("-output", [output_dir], expand_directories = False)
    if readable_source_maps:
        args.add("-readablesourcemaps")
    args.add_all(kotlincopts, format_each = "-kotlincOptions=%s")
    args.add_joined("-classpath", classpath, join_with = ctx.configuration.host_path_separator)
    args.add_joined("-klibs", klibs, join_with = ctx.configuration.host_path_separator)
    args.add_all(srcs, map_each = _kt_src_path)

    ctx.actions.run(
        inputs = depset(srcs, transitive = [classpath, klibs]),
        outputs = [output_dir],
        executable = cleaner,
        arguments = [args],
        execution_requirements = {"supports-workers": "1"},
        mnemonic = "K2kClean",
        progress_message = "Cleaning Kotlin sources: %{label}",
    )

def _k2k_clean_impl(ctx):
    # Contains the Kotlin sources and the source maps of the ones modified by the cleaner.
    kt_all_dir = ctx.actions.declare_directory(ctx.label.name + ".kt-all")

    k2k_clean_action(
        ctx,
        cleaner = ctx.executable._cleaner,
        srcs = ctx.files.srcs,
        output_dir = kt_all_dir,
        classpath = depset(
            transitive = [
                dep[JavaInfo].transitive_compile_time_jars
                for dep in ctx.attr.deps + [ctx.attr._jre]
            ],
        ),
        kotlincopts = ["-module-name=" + _derive_module_name(ctx)] + ctx.attr.kotlincopts,
        readable_source_maps = ctx.attr.readable_source_maps,
    )

    # Only contains the Kotlin sources, so that it can be passed to a Kotlin compilation.
    kt_dir = ctx.actions.declare_directory(ctx.label.name + ".kt")
    filter_args = ctx.actions.args()
    filter_args.add_all([kt_all_dir, kt_dir], expand_directories = False)
    ctx.actions.run_shell(
        inputs = [kt_all_dir],
        outputs = [kt_dir],
        arguments = [filter_args],
        mnemonic = "K2kFilter",
        progress_message = "Filtering cleaned Kotlin sources: %{label}",
        command = """
            set -euo pipefail
            out="$(pwd)/$2"
            cd -- "$1"
            find . -name '*.kt' -exec cp --parents -t "$out" {} +
        """,
    )

    return [
        DefaultInfo(files = depset([kt_all_dir])),
        OutputGroupInfo(kt = depset([kt_dir])),
    ]

k2k_clean = rule(
    implementation = _k2k_clean_impl,
    attrs = {
        "srcs": attr.label_list(
            mandatory = True,
            allow_files = [".kt"],
            doc = "The list of Kotlin source files to clean.",
        ),
        "deps": attr.label_list(
            doc = "The list of compiled libraries / dependencies to put on the classpath.",
            providers = [JavaInfo],
        ),
        "kotlincopts": attr.string_list(
            doc = "Additional kotlinc flags passed to K2K FIR analysis.",
        ),
        "readable_source_maps": attr.bool(
            default = False,
            doc = "Whether to generate human-readable .kt.mappings files.",
        ),
        "_cleaner": attr.label(
            default = Label("//third_party/java_src/xplat/j2kt/k2k/java/com/google/j2kt/k2k:cleaner"),
            executable = True,
            cfg = "exec",
        ),
        "_jre": attr.label(
            default = Label("//third_party/java_src/xplat/j2kt/jre/java:jre-j2kt-jvm"),
        ),
    },
    doc = "Cleans a list of Kotlin sources using K2K and provides the cleaned sources.",
)
