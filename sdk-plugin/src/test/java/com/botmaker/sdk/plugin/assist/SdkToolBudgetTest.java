// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.ToolSchema;
import com.botmaker.sdk.plugin.map.MapReport;
import com.botmaker.sdk.plugin.plan.PlanTools;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the SDK's tools cost an assistant before it calls one: each tool's name, description and input schema as
 * Studio serves them ({@code sdk_<name>}, the description followed by " (from BotMaker SDK)", the schema written as
 * Studio's {@code McpTools.schemaOf} writes it), and the guide {@code plugin_guide} answers. A client that does not
 * defer tools pays all of it on every request. The sizes are written to {@code target/sdk-tool-budget.tsv}, biggest
 * first. The guide may not pass {@link #GUIDE_CEILING}, nor the tools {@link #PER_TOOL} each on average: a new tool
 * brings its own share, and only wording grown past it fails. Studio's own tools have their own budget
 * ({@code McpBudgetTest}).
 */
class SdkToolBudgetTest {

    /**
     * Characters of the guide; about four to a token. 3,121 on 2026-12-07, when the budget became proportional (the
     * user's call: a fixed ceiling was raised by hand at each new tool, eleven times).
     */
    static final int GUIDE_CEILING = 3_500;

    /**
     * Characters per tool on average, its name, description and schema; about a tenth over the 1,223 of 42 tools on
     * 2026-12-07. Before then one ceiling held the tools and the guide together, raised at each new tool: 44,939 on
     * 2026-10-15, before the tools
     * were typed and merged; 44,060 once typed, measured with the nested schema Studio writes (crop_pictures takes
     * boxes, try_input inputs, edit_map one of its actions), 61 tools where there were 63; 39,790 once the flow,
     * picture, tag and setup tools were merged, 37 tools. The ceiling leaves about a tenth over that. Raised by
     * 500 on 2026-11-04, to 43,918, when way_when, input_when and look_when took a fact, its test and its value as
     * fields in place of Java text: three fields on each of three actions. Raised to 46,500 on 2026-11-24, at
     * 46,142, when the explore crew's workers took their actions on the explore tool: the Reader's look, rank_presses
     * and apply_edit, the Evaluator's progress, record_finding and propose_done. Raised to 47,000 on 2026-11-27, at
     * 46,973 before its wording was cut, when setup took set_density, add_marker an element and apply_edit
     * save_element. Raised to 47,200 on 2026-11-27, at 47,043 after its two new fields' wording was cut, when
     * save_element took shape, a list of the user's read whole, and data, words that are the user's. Raised to 47,700
     * on 2026-11-27, at 47,549 after their wording was cut, when edit_map took way_pick (a row a parameter picks)
     * and set_clue (an element found by part of its text). Raised to 48,700 on 2026-11-28, at 48,246 after its
     * wording was cut, when survey_area came for scrolling areas. Raised to 49,500 on 2026-11-28, at 49,322 after
     * their wording was cut, when list_goals and edit_goals came (a sign-in goal, a delete). Raised to 51,500 on
     * 2026-11-29, at about 51,000 after their wording was cut, when edit_plan came (an action, a plan, a tier, first)
     * and edit_goals took done and fact, any goal a bot writes. Raised to 54,000 on 2026-12-06, the user's call, at
     * 53,701 after accounts, worlds and a look's standalone flag, with every description kept as written.
     */
    static final int PER_TOOL = 1_350;

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String FROM = " (from BotMaker SDK)";

    @Test
    void theSdksToolsStayWithinTheirBudget() throws Exception {
        List<Cost> costs = new ArrayList<>();
        for (AssistantTool<?> tool : SdkAssist.and(MapReport.TOOLS, PlanTools.TOOLS)) {
            costs.add(new Cost("sdk_" + tool.name(), tool.description().length() + FROM.length(),
                    JSON.writeValueAsString(schema(tool.schema().fields(), tool.schema().actions())).length()));
        }
        costs.sort(Comparator.comparingInt(Cost::chars).reversed());
        int guide = SdkAssist.GUIDE.length();
        int tools = costs.stream().mapToInt(Cost::chars).sum();
        int total = guide + tools;

        StringBuilder report = new StringBuilder("tool\tchars\tdescription\tschema\n");
        report.append("(guide)\t").append(guide).append("\t\t\n");
        costs.forEach(c -> report.append(c.name()).append('\t').append(c.chars()).append('\t')
                .append(c.description()).append('\t').append(c.schema()).append('\n'));
        report.append("(total, ").append(costs.size()).append(" tools)\t").append(total).append("\t\t\n");
        Path out = Path.of("target", "sdk-tool-budget.tsv");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report);

        assertTrue(guide <= GUIDE_CEILING, "The SDK's guide is " + guide + " characters, past its " + GUIDE_CEILING
                + " budget: shorten what grew.");
        int budget = costs.size() * PER_TOOL;
        assertTrue(tools <= budget, "The SDK's " + costs.size() + " tools are " + tools + " characters, past their "
                + budget + " budget (" + PER_TOOL + " each): shorten what grew (" + out.toAbsolutePath() + ").");
    }

    /** One tool's size as {@code tools/list} sends it. */
    private record Cost(String name, int description, int schema) {
        int chars() {
            return name.length() + description + schema;
        }
    }

    /** {@code fields} as Studio's {@code McpTools.schemaOf} writes them: nested objects, lists, actions said flat. */
    private static Map<String, Object> schema(List<ToolSchema.Field> fields, List<ToolSchema.Action> actions) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (ToolSchema.Field field : fields) {
            Map<String, Object> property = new LinkedHashMap<>();
            property.put("type", field.kind().jsonType());
            switch (field.kind()) {
                case TEXT_LIST -> property.put("items", Map.of("type", "string"));
                case CHOICE_LIST -> property.put("items", Map.of("type", "string", "enum", field.choices()));
                case RECORD -> property.putAll(schema(field.fields(), List.of()));
                case RECORD_LIST -> property.put("items", schema(field.fields(), field.oneOf()));
                case TEXT_MAP -> property.put("additionalProperties", Map.of("type", "string"));
                default -> {
                    if (!field.choices().isEmpty()) property.put("enum", field.choices());
                }
            }
            String description = field.name().equals(AssistantTool.ACTION) && !actions.isEmpty()
                    ? actions.stream().map(a -> a.id() + "(" + String.join(", ", a.required()) + ")"
                    + (a.description().isEmpty() ? "" : ": " + a.description())).collect(Collectors.joining("; "))
                    : field.description() + (field.actions().isEmpty() ? "" : " (" + String.join(", ", field.actions())
                    + ")");
            if (!description.isBlank()) property.put("description", description.strip());
            properties.put(field.name(), property);
            if (!field.optional()) required.add(field.name());
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", required);
        schema.put("additionalProperties", false);
        return schema;
    }
}
