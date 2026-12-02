#!/usr/bin/env python3
"""Verify critical assertions against deliberate production regressions.

Run from any directory. Each mutation must fail a JUnit assertion; compile or
toolchain failures do not count. Sources are restored in finally blocks.
"""
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "shared/src/commonMain/kotlin/com/parachord/shared"
MUTATIONS = [
    ("playback/QueueManager.kt", "upNext.removeAt(0)", "upNext.removeAt(upNext.lastIndex)", "QueueBehaviorTest"),
    ("resolver/ResolverModels.kt", "if (titleMatch && artistMatch)", "if (titleMatch || artistMatch)", "ResolverBehaviorTest"),
    ("sync/PlaylistMerge.kt", "removeAll(removed)", "removeAll(emptySet<String>())", "SyncBehaviorTest"),
    ("api/LastFmClient.kt", "apply(build)", "Unit", "ProviderHttpBehaviorTest"),
]


def run(suite=None):
    command = [str(ROOT / "gradlew"), "--project-dir", str(ROOT), ":shared:testDebugUnitTest", "--console=plain"]
    if suite:
        command += ["--tests", f"com.parachord.shared.{suite}"]
    return subprocess.run(command, cwd=ROOT, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=600)


def main():
    baseline = run()
    if baseline.returncode:
        raise SystemExit(f"Baseline failed; mutations were not applied:\n{baseline.stdout}")
    for file, before, after, suite in MUTATIONS:
        target = BASE / file
        original = target.read_text()
        if original.count(before) != 1:
            raise SystemExit(f"Mutation target must match once: {file}")
        report = ROOT / f"shared/build/test-results/testDebugUnitTest/TEST-com.parachord.shared.{suite}.xml"
        report.unlink(missing_ok=True)
        try:
            target.write_text(original.replace(before, after))
            result = run(suite)
            failures = ET.parse(report).findall(".//failure") if report.exists() else []
            assertion_failed = any("Assertion" in f.get("type", "") or "ComparisonFailure" in f.get("type", "") for f in failures)
            if result.returncode == 0 or not assertion_failed:
                raise SystemExit(f"Mutation escaped or failed before assertions: {file}\n{result.stdout}")
            print(f"Detected: {file}")
        finally:
            target.write_text(original)
    # Recompile restored sources so subsequent build/test artifacts agree.
    restored = run()
    if restored.returncode:
        raise SystemExit(restored.stdout)
    print(f"{len(MUTATIONS)}/{len(MUTATIONS)} targeted mutations detected; restored suite passes.")


if __name__ == "__main__":
    main()
