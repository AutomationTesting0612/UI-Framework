package com.ui.framework.runner;

import org.junit.platform.suite.api.*;
import org.springframework.test.context.ContextConfiguration;

import static io.cucumber.junit.platform.engine.Constants.*;



@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("feature")
@SelectPackages("com.ui.framework.stepDef")
@ContextConfiguration(classes = Object.class)
@ConfigurationParameter(key = FILTER_TAGS_PROPERTY_NAME, value = "@test")
public class TestRunner {



}
