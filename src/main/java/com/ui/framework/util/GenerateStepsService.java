package com.ui.framework.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class GenerateStepsService {

    private final OpenAiChatModel chatModel;
    private final ObjectMapper mapper = new ObjectMapper();

    public GenerateStepsService(OpenAiChatModel chatModel) {
        this.chatModel = chatModel;
    }

    public String generateSteps(String url, String featureName,
                                String email, String password, String subject, String browser, boolean useLLM,
                                String html) throws Exception {
        Document doc = Jsoup.parse(html);
        Elements elements = doc.select("input, button, select, textarea, a");

        List<Map<String, Object>> steps = new ArrayList<>();
        AtomicInteger counter = new AtomicInteger(1);

        for (Element el : elements) {
            String tag = el.tagName().toUpperCase();
            String action = "click";
            String type = el.attr("type").toLowerCase();

            if (tag.equals("INPUT")) {
                if (Arrays.asList("text", "email", "password", "number").contains(type)) {
                    action = "text";
                } else if ("checkbox".equals(type)) {
                    action = "check";
                } else if ("radio".equals(type)) {
                    action = "radio";
                }
            } else if ("SELECT".equals(tag)) {
                action = "select";
            }

            String label = !el.text().isBlank() ? el.text()
                    : !el.attr("name").isBlank() ? el.attr("name")
                    : !el.attr("id").isBlank() ? el.attr("id")
                    : !el.attr("placeholder").isBlank() ? el.attr("placeholder")
                    : tag;

            String value = "";
            if ("INPUT".equals(tag) && "text".equals(action)) {
                value = el.attr("placeholder").isEmpty() ? "sample_value" : el.attr("placeholder");
            } else if ("SELECT".equals(tag)) {
                value = el.select("option[selected]").text();
                if (value.isEmpty()) value = "sample_option";
            }

            // ✅ Decide based on useLLM flag
            String xpath = useLLM
                    ? getStableXPath(el.outerHtml(), label)
                    : generateFallbackXPath(el.outerHtml(), label);

            Map<String, Object> step = new LinkedHashMap<>();
            step.put("srno", counter.getAndIncrement());
            step.put("action", action);
            step.put("xpath", xpath);
            step.put("value", value);
            step.put("label", label);

            steps.add(step);
        }

        if (steps.isEmpty()) {
            Map<String, Object> placeholder = new LinkedHashMap<>();
            placeholder.put("srno", 1);
            placeholder.put("action", "noop");
            placeholder.put("xpath", "");
            placeholder.put("value", "");
            placeholder.put("label", "No actionable elements found");
            steps.add(placeholder);
        }

        Map<String, Object> featureData = new LinkedHashMap<>();
        featureData.put("url", url);
        featureData.put("feature_name", featureName);
        featureData.put("email", email);
        featureData.put("password", password);
        featureData.put("browser", browser);
        featureData.put("subject", subject);

        Map<String, Object> datasets = new LinkedHashMap<>();
        datasets.put("1", steps);
        featureData.put("datasets", datasets);

        Map<String, Object> finalJson = new LinkedHashMap<>();
        finalJson.put("report", null);
        finalJson.put("feature_data_list", List.of(featureData));

        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(finalJson);
    }


    private String getStableXPath(String elementHtml, String label) {
        if (chatModel != null) {
            try {
                String prompt = """
                    You are an expert at generating stable XPath selectors.

                    Rules:
                    - Respond ONLY with JSON object { "xpath": "..." }
                    - Avoid IDs or classes that look auto-generated or dynamic (e.g., random numbers, GUIDs).
                    - Prefer stable attributes: id, name, aria-label, placeholder, text().
                    - Do not return brittle index-based selectors like //div[2]/span[3].
                    - If nothing stable exists, use a meaningful text() fallback.

                    Element label: %s
                    Element HTML:
                    %s
                    """.formatted(label, elementHtml);

                ChatResponse response = chatModel.call(new Prompt(prompt));
                String content = response.getResult().getOutput().getContent();
                Map<String, String> parsed = mapper.readValue(content, Map.class);
                String xpath = parsed.getOrDefault("xpath", "");
                if (xpath != null && !xpath.isBlank()) {
                    return xpath;
                }
            } catch (Exception e) {
                e.printStackTrace(); // fallback if AI fails
            }
        }

        // ✅ Fallback to local XPath generator if AI not available or fails
        return generateFallbackXPath(elementHtml, label);
    }

    private String generateFallbackXPath(String elementHtml, String label) {
        Document tmpDoc = Jsoup.parse(elementHtml);
        Element el = tmpDoc.body().children().first();

        if (el == null) {
            return "//" + label.toLowerCase().replace(" ", "_");
        }

        if (!el.id().isEmpty()) {
            return "//*[@id='" + el.id() + "']";
        }
        if (!el.attr("name").isEmpty()) {
            return "//*[@name='" + el.attr("name") + "']";
        }
        if (!el.attr("aria-label").isEmpty()) {
            return "//*[@aria-label='" + el.attr("aria-label") + "']";
        }
        if (!el.attr("placeholder").isEmpty()) {
            return "//*[@placeholder='" + el.attr("placeholder") + "']";
        }

        return "//" + el.tagName().toLowerCase() + "[contains(text(),'" + label + "')]";
    }
}
