package com.PRACTISE.main;

import com.PRACTISE.agents.SimulationManagerAgent;
import jade.core.Profile;
import jade.core.ProfileImpl;
import jade.core.Runtime;
import jade.wrapper.AgentController;
import jade.wrapper.ContainerController;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Line2D;
import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class Main extends JFrame {

    public static final Map<String, Object> simulationState = new ConcurrentHashMap<>();
    private final DrawingPanel drawingPanel;

    private JLabel avgWaitTimeLabel;
    private JLabel totalCarsPassedLabel;
    private JLabel currentModeLabel;

    public Main() {
        setTitle("Smart Traffic Management Simulation");
        setSize(800, 920);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        JPanel dashboardPanel = createDashboardPanel();
        add(dashboardPanel, BorderLayout.NORTH);

        drawingPanel = new DrawingPanel();
        add(drawingPanel, BorderLayout.CENTER);

        JPanel controlPanel = createControlPanel();
        add(controlPanel, BorderLayout.SOUTH);

        // Initialize all shared state maps
        Map<String, List<String>> laneQueues = new ConcurrentHashMap<>();
        for (String lane : new String[]{"North", "South", "East", "West"}) {
            laneQueues.put(lane, new CopyOnWriteArrayList<>());
        }
        simulationState.put("laneQueues", laneQueues);
        simulationState.put("vehicles", new ConcurrentHashMap<String, Point>());
        simulationState.put("emergency_vehicles", new ConcurrentHashMap<String, Point>());
        simulationState.put("vip_vehicles", new ConcurrentHashMap<String, Point>());


        new Thread(this::startJadePlatform).start();

        // This timer handles repainting and RESPONSIVENESS
        Timer timer = new Timer(50, e -> {
            simulationState.put("panel_width", drawingPanel.getWidth());
            simulationState.put("panel_height", drawingPanel.getHeight());
            drawingPanel.repaint();
            updateDashboard();
        });
        timer.start();
    }

    private JPanel createDashboardPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 5));
        panel.setBackground(Color.BLACK);

        avgWaitTimeLabel = new JLabel("Avg Wait Time: 0.00s");
        avgWaitTimeLabel.setForeground(Color.WHITE);
        avgWaitTimeLabel.setFont(new Font("Arial", Font.BOLD, 16));
        panel.add(avgWaitTimeLabel);

        totalCarsPassedLabel = new JLabel("Total Cars Passed: 0");
        totalCarsPassedLabel.setForeground(Color.WHITE);
        totalCarsPassedLabel.setFont(new Font("Arial", Font.BOLD, 16));
        panel.add(totalCarsPassedLabel);

        currentModeLabel = new JLabel("Mode: INTELLIGENT");
        currentModeLabel.setForeground(Color.CYAN);
        currentModeLabel.setFont(new Font("Arial", Font.BOLD, 16));

        panel.add(currentModeLabel);
        return panel;
    }

    private JPanel createControlPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));

        JButton intelligentButton = new JButton("Switch to Intelligent Mode");
        intelligentButton.addActionListener(e -> {
            simulationState.put("control_mode", "INTELLIGENT");
            currentModeLabel.setText("Mode: INTELLIGENT");
            currentModeLabel.setForeground(Color.CYAN);
        });
        panel.add(intelligentButton);

        JButton traditionalButton = new JButton("Switch to Traditional Mode");
        traditionalButton.addActionListener(e -> {
            simulationState.put("control_mode", "TRADITIONAL_TIMER");
            currentModeLabel.setText("Mode: TRADITIONAL");
            currentModeLabel.setForeground(Color.ORANGE);
        });
        panel.add(traditionalButton);

        JButton resetButton = new JButton("Reset Metrics");
        resetButton.addActionListener(e -> simulationState.put("reset_metrics", true));
        panel.add(resetButton);

        return panel;
    }

    private void updateDashboard() {
        String avgWait = (String) simulationState.getOrDefault("avg_wait_time", "0.00");
        String totalCars = (String) simulationState.getOrDefault("total_cars_passed", "0");
        avgWaitTimeLabel.setText("Avg Wait Time: " + avgWait + "s");
        totalCarsPassedLabel.setText("Total Cars Passed: " + totalCars);
    }

    private void startJadePlatform() {
        try {
            Runtime rt = Runtime.instance();
            Profile profile = new ProfileImpl();
            profile.setParameter(Profile.CONTAINER_NAME, "Main-Container");
            profile.setParameter(Profile.MAIN_HOST, "localhost");
            ContainerController mainContainer = rt.createMainContainer(profile);
            AgentController simManager = mainContainer.createNewAgent("SimManager", SimulationManagerAgent.class.getName(), null);
            simManager.start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Main frame = new Main();
            frame.setVisible(true);
        });
    }

    private static class DrawingPanel extends JPanel {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2d = (Graphics2D) g;
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            int roadWidth = 80;

            // --- UI UPGRADE: New Color Scheme ---
            g2d.setColor(new Color(176, 224, 230)); // Light Aqua Blue (PowderBlue)
            g2d.fillRect(0, 0, width, height);

            g2d.setColor(new Color(60, 60, 60)); // Darker Asphalt
            // --- END OF UPGRADE ---
            g2d.fillRect(width / 2 - roadWidth / 2, 0, roadWidth, height);
            g2d.fillRect(0, height / 2 - roadWidth / 2, width, roadWidth);

            g2d.setColor(Color.WHITE);
            Stroke dashed = new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{9}, 0);
            g2d.setStroke(dashed);
            int laneOffset = roadWidth / 4;
            g2d.draw(new Line2D.Float(width / 2 - laneOffset, 50, width / 2 - laneOffset, height / 2 - roadWidth / 2 - 10));
            g2d.draw(new Line2D.Float(width / 2 + laneOffset, 50, width / 2 + laneOffset, height / 2 - roadWidth / 2 - 10));
            g2d.draw(new Line2D.Float(width / 2 - laneOffset, height / 2 + roadWidth / 2 + 10, width / 2 - laneOffset, height - 50));
            g2d.draw(new Line2D.Float(width / 2 + laneOffset, height / 2 + roadWidth / 2 + 10, width / 2 + laneOffset, height - 50));
            g2d.draw(new Line2D.Float(80, height / 2 - laneOffset, width / 2 - roadWidth / 2 - 10, height / 2 - laneOffset));
            g2d.draw(new Line2D.Float(80, height / 2 + laneOffset, width / 2 - roadWidth / 2 - 10, height / 2 + laneOffset));
            g2d.draw(new Line2D.Float(width / 2 + roadWidth / 2 + 10, height / 2 - laneOffset, width - 80, height / 2 - laneOffset));
            g2d.draw(new Line2D.Float(width / 2 + roadWidth / 2 + 10, height / 2 + laneOffset, width - 80, height / 2 + laneOffset));
            g2d.setStroke(new BasicStroke());

            g2d.setColor(Color.WHITE);
            g2d.setFont(new Font("Arial", Font.BOLD, 16));
            g2d.drawString("NORTH", width / 2 - 30, 30);
            g2d.drawString("SOUTH", width / 2 - 30, height - 15);
            g2d.drawString("WEST", 15, height / 2 + 5);
            g2d.drawString("EAST", width - 50, height / 2 + 5);

            Map<String, String> lightStates = (Map<String, String>) simulationState.get("Intersection-1_lights");
            if (lightStates != null) {
                drawTrafficLight(g2d, width / 2 - roadWidth / 2, height / 2 - roadWidth / 2, lightStates.getOrDefault("North", "RED"));
                drawTrafficLight(g2d, width / 2 + roadWidth / 2, height / 2 + roadWidth / 2, lightStates.getOrDefault("South", "RED"));
                drawTrafficLight(g2d, width / 2 + roadWidth / 2, height / 2 - roadWidth / 2, lightStates.getOrDefault("East", "RED"));
                drawTrafficLight(g2d, width / 2 - roadWidth / 2, height / 2 + roadWidth / 2, lightStates.getOrDefault("West", "RED"));
            }

            Map<String, Point> vehiclePositions = (Map<String, Point>) simulationState.get("vehicles");
            if (vehiclePositions != null) {
                g2d.setColor(Color.CYAN);
                for (Point pos : vehiclePositions.values()) {
                    g2d.fillOval(pos.x - 6, pos.y - 6, 12, 12);
                }
            }

            Map<String, Point> vipVehiclePositions = (Map<String, Point>) simulationState.get("vip_vehicles");
            if (vipVehiclePositions != null) {
                g2d.setColor(Color.ORANGE);
                for (Point pos : vipVehiclePositions.values()) {
                    g2d.fillOval(pos.x - 7, pos.y - 7, 14, 14);
                }
            }

            Map<String, Point> emergencyVehiclePositions = (Map<String, Point>) simulationState.get("emergency_vehicles");
            if (emergencyVehiclePositions != null) {
                g2d.setColor(Color.RED);
                for (Point pos : emergencyVehiclePositions.values()) {
                    g2d.fillOval(pos.x - 8, pos.y - 8, 16, 16);
                }
            }

            String incidentInfo = (String) simulationState.get("incident_Intersection-1");
            if (incidentInfo != null) {
                String[] parts = incidentInfo.split(";");
                String blockedLane = parts[0];
                String cause = parts.length > 1 ? parts[1] : "Blockage";
                g2d.setColor(new Color(255, 215, 0));
                Font incidentFont = new Font("Arial", Font.BOLD, 14);
                g2d.setFont(incidentFont);
                switch (blockedLane) {
                    case "North": g2d.fillRect(width / 2 - roadWidth / 2, height / 2 - roadWidth / 2 - 10, roadWidth, 10); g2d.drawString(cause, width / 2 + 5, height / 2 - roadWidth / 2 - 15); break;
                    case "South": g2d.fillRect(width / 2 - roadWidth / 2, height / 2 + roadWidth / 2, roadWidth, 10); g2d.drawString(cause, width / 2 + 5, height / 2 + roadWidth / 2 + 25); break;
                    case "East": g2d.fillRect(width / 2 + roadWidth / 2, height / 2 - roadWidth / 2, 10, roadWidth); g2d.drawString(cause, width / 2 + roadWidth / 2 + 15, height / 2); break;
                    case "West": g2d.fillRect(width / 2 - roadWidth / 2 - 10, height / 2 - roadWidth / 2, 10, roadWidth); g2d.drawString(cause, width / 2 - roadWidth / 2 - 90, height / 2); break;
                }
            }
        }

        private void drawTrafficLight(Graphics2D g2d, int x, int y, String state) {
            g2d.setColor(Color.BLACK);
            g2d.fillRoundRect(x - 10, y - 20, 20, 40, 5, 5);

            if (state.equals("GREEN")) {
                g2d.setColor(new Color(50, 50, 50));
                g2d.fillOval(x - 7, y - 15, 14, 14);
                g2d.setColor(Color.GREEN.brighter());
                g2d.fillOval(x - 7, y + 1, 14, 14);
            } else {
                g2d.setColor(Color.RED.brighter());
                g2d.fillOval(x - 7, y - 15, 14, 14);
                g2d.setColor(new Color(0, 50, 0));
                g2d.fillOval(x - 7, y + 1, 14, 14);
            }
        }
    }
}

