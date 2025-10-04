package com.ui.framework.runner;


import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;

@CucumberContextConfiguration
@SpringBootTest(properties = {
        "test-data.folder=src/test/resources/jsonfiles"
})
public class CucumberTestContextConfig {
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
}
