package pt.ua.MovingTree.acceptance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.TestTag;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

/**
 * Writes the Cucumber scenarios tagged with a user story to a JUnit report that
 * Xray imports as Tests linked to the matching MT requirement.
 */
public class XrayCucumberReportListener implements TestExecutionListener {

    private static final Pattern USER_STORY_TAG = Pattern.compile("^US_(\\d{2})$");
    private static final int FIRST_USER_STORY = 1;
    private static final int LAST_USER_STORY = 23;
    private static final int FIRST_REQUIREMENT = 29;
    private static final String SERVICE_INDICATORS_REQUIREMENT = "MT-51";

    private final Map<String, Long> startedAt = new HashMap<>();
    private final List<ScenarioResult> scenarios = new ArrayList<>();
    private TestPlan testPlan;

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        this.testPlan = testPlan;
    }

    @Override
    public void executionStarted(TestIdentifier testIdentifier) {
        if (isCucumberScenario(testIdentifier)) {
            startedAt.put(testIdentifier.getUniqueId(), System.nanoTime());
        }
    }

    @Override
    public void executionFinished(TestIdentifier testIdentifier, TestExecutionResult result) {
        if (!isCucumberScenario(testIdentifier)) {
            return;
        }

        List<String> requirements = requirements(testIdentifier.getTags());
        if (requirements.isEmpty()) {
            return;
        }

        Long start = startedAt.remove(testIdentifier.getUniqueId());
        double seconds = start == null ? 0 : (System.nanoTime() - start) / 1_000_000_000.0;
        scenarios.add(new ScenarioResult(
                className(testIdentifier),
                testIdentifier.getDisplayName(),
                String.join(",", requirements),
                result,
                seconds));
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        if (scenarios.isEmpty()) {
            return;
        }

        Path output = Path.of("target", "xray-reports", "TEST-cucumber.xml");
        try {
            Files.createDirectories(output.getParent());
            Files.writeString(output, render());
        } catch (IOException error) {
            throw new IllegalStateException("Could not write the Xray Cucumber report", error);
        }
    }

    static String requirementKey(String tagName) {
        Matcher matcher = USER_STORY_TAG.matcher(tagName);
        if (matcher.matches()) {
            int story = Integer.parseInt(matcher.group(1));
            if (story >= FIRST_USER_STORY && story <= LAST_USER_STORY) {
                return "MT-" + (FIRST_REQUIREMENT + story - FIRST_USER_STORY);
            }
            return null;
        }
        if ("SC_24".equals(tagName)) {
            return SERVICE_INDICATORS_REQUIREMENT;
        }
        return null;
    }

    private static boolean isCucumberScenario(TestIdentifier identifier) {
        return identifier.isTest() && identifier.getUniqueId().contains("[engine:cucumber]");
    }

    private static List<String> requirements(Set<TestTag> tags) {
        Set<String> keys = new LinkedHashSet<>();
        for (TestTag tag : tags) {
            String key = requirementKey(tag.getName());
            if (key != null) {
                keys.add(key);
            }
        }
        return List.copyOf(keys);
    }

    private String className(TestIdentifier identifier) {
        if (testPlan == null) {
            return "cucumber";
        }
        return testPlan.getParent(identifier)
                .map(TestIdentifier::getDisplayName)
                .orElse("cucumber");
    }

    private String render() {
        int failures = (int) scenarios.stream()
                .filter(scenario -> scenario.result().getStatus() == TestExecutionResult.Status.FAILED)
                .count();
        int skipped = (int) scenarios.stream()
                .filter(scenario -> scenario.result().getStatus() == TestExecutionResult.Status.ABORTED)
                .count();
        double totalTime = scenarios.stream().mapToDouble(ScenarioResult::seconds).sum();

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<testsuites tests=\"").append(scenarios.size())
                .append("\" failures=\"").append(failures)
                .append("\" errors=\"0\" skipped=\"").append(skipped).append("\">\n");
        xml.append("  <testsuite name=\"Cucumber acceptance tests\" tests=\"")
                .append(scenarios.size())
                .append("\" failures=\"").append(failures)
                .append("\" errors=\"0\" skipped=\"").append(skipped)
                .append("\" time=\"").append(formatSeconds(totalTime)).append("\">\n");
        for (ScenarioResult scenario : scenarios) {
            xml.append("    <testcase classname=\"").append(escape(scenario.className()))
                    .append("\" name=\"").append(escape(scenario.name()))
                    .append("\" time=\"").append(formatSeconds(scenario.seconds())).append("\">\n");
            xml.append("      <properties><property name=\"requirements\" value=\"")
                    .append(escape(scenario.requirements())).append("\"/></properties>\n");
            if (scenario.result().getStatus() == TestExecutionResult.Status.FAILED) {
                Throwable throwable = scenario.result().getThrowable().orElse(null);
                String message = throwable == null ? "" : String.valueOf(throwable.getMessage());
                String stack = throwable == null ? "" : stackTrace(throwable);
                xml.append("      <failure message=\"").append(escape(message))
                        .append("\" type=\"").append(escape(throwable == null ? "AssertionError" : throwable.getClass().getName()))
                        .append("\">").append(escape(stack)).append("</failure>\n");
            } else if (scenario.result().getStatus() == TestExecutionResult.Status.ABORTED) {
                xml.append("      <skipped/>\n");
            }
            xml.append("    </testcase>\n");
        }
        xml.append("  </testsuite>\n");
        xml.append("</testsuites>\n");
        return xml.toString();
    }

    private static String formatSeconds(double seconds) {
        return String.format(java.util.Locale.ROOT, "%.3f", seconds);
    }

    private static String stackTrace(Throwable throwable) {
        java.io.StringWriter writer = new java.io.StringWriter();
        throwable.printStackTrace(new java.io.PrintWriter(writer));
        return writer.toString();
    }

    private static String escape(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private record ScenarioResult(
            String className,
            String name,
            String requirements,
            TestExecutionResult result,
            double seconds) {
    }
}
