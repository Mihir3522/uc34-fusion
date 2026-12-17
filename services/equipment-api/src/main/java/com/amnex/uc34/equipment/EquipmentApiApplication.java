package com.amnex.uc34.equipment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** DOM-05 Health Index & Alerts, DOM-06 Comparison Analytics, asset + audit APIs. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class EquipmentApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(EquipmentApiApplication.class, args);
    }
}
