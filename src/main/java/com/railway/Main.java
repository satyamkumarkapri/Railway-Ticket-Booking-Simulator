package com.railway;

import com.railway.config.AppConfig;
import com.railway.ui.console.RailwayConsoleApp;

import java.util.Scanner;

/**
 * Entry point for the Railway Ticket Booking Simulator (Part 1).
 */
public class Main {

    public static void main(String[] args) {
        AppConfig config = new AppConfig();
        try (Scanner scanner = new Scanner(System.in)) {
            RailwayConsoleApp app = new RailwayConsoleApp(config, scanner);
            app.run();
        }
    }
}
