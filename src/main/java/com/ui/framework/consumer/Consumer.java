package com.ui.framework.consumer;


import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.ExtentTest;

import com.aventstack.extentreports.reporter.ExtentHtmlReporter;
import com.aventstack.extentreports.reporter.configuration.Theme;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ui.framework.model.ActionDetail;
import com.ui.framework.model.ScenarioMain;
import com.ui.framework.model.UIModel;
import com.ui.framework.util.DynamicWebAutomation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;


import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class Consumer {

    private final List<ScenarioMain> receivedMessages = new ArrayList<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    private  ExtentReports extent;



    @Value("${kafka.source-topic}")
    private String sourceTopic;


    @Value("${kafka.destination-topic}")
    private String destinationTopic;

    @Value("${kafka.group.id}")
    private String groupId;

    DynamicWebAutomation automation;
    ScenarioMain scenarioMain;

   @KafkaListener(topics = "${kafka.source-topic}", groupId = "${kafka.group.id}", containerFactory = "manualAckListenerContainerFactory")
    public void consumeMessage(List<String> message, Acknowledgment ack) throws IOException, InterruptedException {
       System.out.println("🔹 Received message from Kafka: " + message);

       List<ScenarioMain> allScenarios;
       try {
           String trimmed = message.stream()
                   .collect(Collectors.joining())
                   .trim();
           if (trimmed.startsWith("[")) {
               allScenarios = objectMapper.readValue(trimmed, new TypeReference<List<ScenarioMain>>() {});
           } else {
               ScenarioMain single = objectMapper.readValue(trimmed, ScenarioMain.class);
               allScenarios = Collections.singletonList(single);
           }
           extent = null;
           setupExtentReports();
           for (ScenarioMain scenario : allScenarios) {
               if (scenario.getFeature_data_list() == null || scenario.getFeature_data_list().isEmpty()) {
                   continue;
               }

               consumeMessage(scenario);

           }

           ack.acknowledge();
           extent.flush(); // Flush only once after all scenarios
           generateAndSendReport(allScenarios);
       }catch (Exception e) {
           e.printStackTrace();
//           generateAndSendReport(scenarioMain);
       }

   }

    public void consumeMessage(ScenarioMain scenario) throws IOException, InterruptedException {

       for (UIModel uiModel : scenario.getFeature_data_list()) {

            ExtentTest test = extent.createTest("Feature: " + uiModel.getFeature_name())
                    .assignCategory("UI API Testing")
                    .assignAuthor("Automation Team");


            try {
            // Iterate through all datasets (key -> string, value -> list of actions)
        for (Map.Entry<String, List<ActionDetail>> datasetEntry : uiModel.getDatasets().entrySet()) {

            List<ActionDetail> actions = datasetEntry.getValue();


            // Convert each ActionDetail to Map<String, String> for compatibility
            List<Map<String, String>> actionSequence = actions.stream()
                    .map(action -> {
                        Map<String, String> map = new HashMap<>();
                        map.put("action", action.getAction());
                        map.put("xpath", action.getXpath());
                        map.put("value", action.getValue());
                        map.put("label", action.getLabel());
                        return map;
                    })
                    .collect(Collectors.toList());

            System.out.println("Running dataset: " + actionSequence);
            automation = new DynamicWebAutomation(extent, test, uiModel.getBrowser(), uiModel.getEmail(), uiModel.getPassword(), uiModel.getSubject(), uiModel.getUrl());

            automation.executeAutomation(actionSequence, uiModel.getFeature_name());

        }
            } catch (Exception e) {
            test.fail("❌ Error while processing feature: " + e.getMessage());
            e.printStackTrace();
        } finally {
            System.out.println("CLosing the browser");
            automation.closeBrowser();  // Ensure browser closes even if error happens
        }
        }

        System.out.println("flush the report...");
        extent.flush();
//        generateAndSendReport(model);
    }

    private void generateAndSendReport(List<ScenarioMain> scenarios) throws IOException {
        String responseTopic = "QATransaction_API_REPORT";
       try {
//        try {
           String htmlContent = new String(Files.readAllBytes(Paths.get("UITestReport.html")), StandardCharsets.UTF_8);
           for (ScenarioMain scenario : scenarios) {
               scenario.setReport(htmlContent);  // Attach same report to each scenario
           }

           File file = new File("UITestReport.html");
           if (!file.delete()) {
               System.err.println("⚠️ Failed to delete APIReport.html");
           }
       }catch (Exception e) {
           e.printStackTrace();
       }


    }

    private  void setupExtentReports() {
        if (extent == null) {
            ExtentHtmlReporter htmlReporter = new ExtentHtmlReporter(new File("UITestReport.html"));
            htmlReporter.config().setDocumentTitle("UI Test Report");
            htmlReporter.config().setReportName("UI Message Processing");
            htmlReporter.config().setTheme(Theme.STANDARD);

            extent = new ExtentReports();
            extent.attachReporter(htmlReporter);
            extent.setSystemInfo("Environment", "Local");
            extent.setSystemInfo("Tester", "Automation Team");
        }

    }


    private String getErrorHtml() {
       return "<!DOCTYPE html>\n" +
               "<html lang=\"en\">\n" +
               "<head>\n" +
               "    <meta charset=\"UTF-8\">\n" +
               "    <title>Error Message</title>\n" +
               "    <style>\n" +
               "        .error-message {\n" +
               "            color: #721c24;\n" +
               "            background-color: #f8d7da;\n" +
               "            border: 1px solid #f5c6cb;\n" +
               "            padding: 15px;\n" +
               "            border-radius: 5px;\n" +
               "            margin: 20px;\n" +
               "            font-family: Arial, sans-serif;\n" +
               "        }\n" +
               "    </style>\n" +
               "</head>\n" +
               "<body>\n" +
               "\n" +
               "<div class=\"error-message\">\n" +
               "    <strong>Error:</strong> Something went wrong. Please try again later.\n" +
               "</div>\n" +
               "\n" +
               "</body>\n" +
               "</html>\n";
    }

}
