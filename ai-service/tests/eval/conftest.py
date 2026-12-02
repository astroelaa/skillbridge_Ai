import pytest


@pytest.hookimpl(hookwrapper=True)
def pytest_runtest_makereport(item, call):
    outcome = yield
    report = outcome.get_result()
    category = next(
        (
            value
            for key, value in item.user_properties
            if key == "eval_category"
        ),
        None,
    )
    if (
        category is not None
        and report.when == "call"
        and not any(
            key == "eval_category"
            for key, _ in report.user_properties
        )
    ):
        report.user_properties.append(("eval_category", category))


def pytest_terminal_summary(terminalreporter):
    results = {}
    reports = [
        report
        for reports in terminalreporter.stats.values()
        for report in reports
        if hasattr(report, "user_properties") and getattr(report, "when", None) == "call"
    ]
    for report in reports:
        category = next(
            (
                value
                for key, value in report.user_properties
                if key == "eval_category"
            ),
            None,
        )
        if category is None:
            continue
        passed, total = results.get(category, (0, 0))
        results[category] = (passed + int(report.passed), total + 1)

    if not results:
        return
    terminalreporter.write_sep("-", "mock eval pass rate by category")
    for category, (passed, total) in sorted(results.items()):
        terminalreporter.write_line(
            f"{category}: {passed}/{total} ({passed / total:.0%})"
        )
