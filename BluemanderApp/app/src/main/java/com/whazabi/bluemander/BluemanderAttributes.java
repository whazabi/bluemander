package com.whazabi.bluemander;

import java.util.HashMap;

public class BluemanderAttributes {
    private static HashMap<String, String> attributes = new HashMap<>();
    public static String BATTERY_VALUE = "a6340ff0-b881-11ee-a506-0242ac120002";

    static {
        attributes.put("9941cd5a-b881-11ee-a506-0242ac120002", "Bluemander Service");
        attributes.put(BATTERY_VALUE, "Battery value");
    }

    public static String lookup(String uuid, String defaultName) {
        String name = attributes.get(uuid);
        return  name == null ? defaultName : name;
    }
}
