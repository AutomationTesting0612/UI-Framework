package com.ui.framework.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ui.framework.model.ScenarioMain;
import com.ui.framework.producer.ProducerService;
import com.ui.framework.util.GenerateStepsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Scanner;

@Controller
@RequestMapping("/generate")
public class UIControllerClass {

    @Value("${application.url}")
    private String url;

    @Value("${application.featureName}")
    private String featureName;

    @Value("${application.email}")
    private String email;

    @Value("${application.password}")
    private String password;

    @Value("${application.subject}")
    private String subject;

    @Value("${application.browser}")
    private String browser;

    @Value("${spring.ai.openai.apikey:}")
    private String apiKey;

    @Value("${kafka.source-topic}")
    private String sourceTopic;

    private final ObjectMapper objectMapper;

    private final ProducerService producerService;

    private final GenerateStepsService generateStepsService;

    private static KafkaTemplate<String, ScenarioMain> kafkaTemplate = null;

    public UIControllerClass(ObjectMapper objectMapper, ProducerService producerService, GenerateStepsService generateStepsService) {
        this.objectMapper = objectMapper;
        this.producerService = producerService;
        this.generateStepsService = generateStepsService;;
    }

    @GetMapping("/form")
    public String showForm() {
        return "generate-form";  // Thymeleaf template
    }

    @PostMapping("/from-html-java")
    public ResponseEntity<byte[]> generateFromHtmlJava(
            @RequestParam String url,
            @RequestParam String featureName,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String subject,
            @RequestParam String browser,
            @RequestBody String html) {

        try {
            // ✅ Write HTML to a temp file
            Path tempFile = Files.createTempFile("input-", ".html");
            Files.writeString(tempFile, html, StandardCharsets.UTF_8);

            // ✅ Run Node.js with file path
            ProcessBuilder pb = new ProcessBuilder(
                    "node", "generateSteps.js",
                    url, featureName, email, password, subject, browser, tempFile.toString()
            );
            pb.directory(new File("src/test/resources/puppeteer"));
            pb.redirectErrorStream(true);

            Process process = pb.start();

            String output;
            try (Scanner scanner = new Scanner(process.getInputStream()).useDelimiter("\\A")) {
                output = scanner.hasNext() ? scanner.next() : "";
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new RuntimeException("Node.js script failed: " + output);
            }

            // ✅ Return JSON directly from Node.js
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + featureName.replaceAll("\\s+", "_") + "-steps.json\"")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(output.getBytes(StandardCharsets.UTF_8));

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500)
                    .body(("❌ Exception: " + e.getMessage()).getBytes(StandardCharsets.UTF_8));
        }
    }





    @PostMapping("/generateXpath")
    public ResponseEntity<String> generateSteps() throws IOException {
        // Call external Node.js script or Selenium to extract steps
        ProcessBuilder pb = new ProcessBuilder("node", "generateSteps.js", url, featureName, email, password, subject, browser);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        String output;
        try (Scanner scanner = new Scanner(process.getInputStream())) {
            output = scanner.useDelimiter("\\A").next();
        }

        // Write JSON output to file
        Path outputPath = Path.of("steps.json");
        Files.writeString(outputPath, output);

        return ResponseEntity.ok("✅ steps.json file generated successfully at: " + outputPath.toAbsolutePath());


//        return ResponseEntity.ok(output); // return step JSON
    }

    @PostMapping("/execute")
    public String uploadTestCases(@RequestParam("file") MultipartFile file, Model model) {
        try {
            // Read file content as text (assuming JSON/CSV/Excel)
            String content = new String(file.getBytes());

            ScenarioMain scenario = objectMapper.readValue(content, ScenarioMain.class);
            // Publish message to Kafka
//            String jsonMessage = objectMapper.writeValueAsString(scenario);
            ProducerService.sendMessage(sourceTopic, scenario);
            Path reportPath = Paths.get("APIReport.html");
            int retries = 60; // check up to 60 times (~60 sec)
            while (retries-- > 0) {
                if (Files.exists(reportPath)) {
                    model.addAttribute("reportAvailable", true);
                    break;
                }
                Thread.sleep(1000L);
            }
            return "generate-form";
        } catch (Exception e) {
            model.addAttribute("error", "❌ Failed to process file: " + e.getMessage());
            return "generate-form";
        }
    }

    @GetMapping("/report/download")
    public ResponseEntity<Resource> downloadReport() throws IOException {
        Path path = Paths.get("APIReport.html"); // adjust your path

        if (!Files.exists(path)) {
            return ResponseEntity.notFound().build();
        }

        ByteArrayResource resource = new ByteArrayResource(Files.readAllBytes(path));

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=extent-report.html")
                .contentType(MediaType.TEXT_HTML)
                .body(resource);
    }


    @GetMapping("api-health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Healthy");
    }
}