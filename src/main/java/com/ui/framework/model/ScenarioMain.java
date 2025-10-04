package com.ui.framework.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ScenarioMain {

    private String description;

    private String report;
    private List<UIModel> feature_data_list;

    public List<UIModel> getFeature_data_list() {
        return feature_data_list;
    }

    public void setFeature_data_list(List<UIModel> feature_data_list) {
        this.feature_data_list = feature_data_list;
    }




    public String getReport() {
        return report;
    }

    public void setReport(String report) {
        this.report = report;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    @Override
    public String toString() {
        return "ScenarioMain{" +
                "description='" + description + '\'' +
                ", report='" + report + '\'' +
                ", feature_data_list=" + feature_data_list +
                '}';
    }
}
