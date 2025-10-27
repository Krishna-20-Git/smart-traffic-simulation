
package com.PRACTISE.agents;

import com.PRACTISE.main.Main;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.TickerBehaviour;
import jade.lang.acl.ACLMessage;

import java.awt.Point;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class VIPVehicleAgent extends Agent {
    private enum VehicleState { APPROACHING, WAITING_FOR_CLEARANCE, CROSSING, EXITING }

    private String targetIntersection;
    private String approachLane;
    private String destinationLane;
    private VehicleState currentState;

    private Point position;
    private Point velocity;
    private int speed = 3;

    @Override
    protected void setup() {
        Object[] args = getArguments();
        if (args != null && args.length == 3) {
            targetIntersection = (String) args[0];
            approachLane = (String) args[1];
            destinationLane = (String) args[2];
            currentState = VehicleState.APPROACHING;

            setInitialPositionAndVelocity();
            Main.simulationState.computeIfAbsent("vip_vehicles", k -> new ConcurrentHashMap<String, Point>());
            updateGUIPosition();

            System.out.println("🔶 VIP VEHICLE " + getAID().getName() + " dispatched towards " + targetIntersection + " from " + approachLane);

            // --- NEW: Send APPROACHING message for priority ---
            sendMessage("VIP_APPROACHING;" + approachLane);
            // --- Also block the road axis ---
            sendMessage("VIP_BLOCK;" + approachLane);


            addBehaviour(new TickerBehaviour(this, 50) {
                @Override
                protected void onTick() {
                    updateStateAndMove();
                    updateGUIPosition();
                }
            });
        }
    }

    private void updateStateAndMove() {
        Map<String, Integer> dimensions = getPanelDimensions();
        int panelWidth = dimensions.get("width");
        int panelHeight = dimensions.get("height");
        int roadWidth = 80;

        // Simplified stop line check for VIP (just needs to reach intersection area)
        int intersectionBoundary = panelHeight / 2 - roadWidth ; // Adjust as needed

        String incidentInfo = (String) Main.simulationState.get("incident_" + targetIntersection);
        String blockedLane = (incidentInfo != null) ? incidentInfo.split(";")[0] : null;

        if (approachLane.equals(blockedLane)) {
            System.out.println("   -> " + getLocalName() + " (VIP at " + approachLane + ") is stuck behind incident. Not moving.");
            velocity = new Point(0, 0); return;
        }


        switch (currentState) {
            case APPROACHING:
                // VIPs drive towards the center without stopping at a specific line initially
                boolean nearCenter = position.distance(panelWidth / 2, panelHeight / 2) < roadWidth; // Check proximity to center

                if (nearCenter) {
                    currentState = VehicleState.WAITING_FOR_CLEARANCE; // Check clearance before entering intersection center
                } else {
                    velocity = calculateVelocity(new Point(panelWidth / 2, panelHeight / 2)); // Head towards center
                    move();
                }
                break;

            case WAITING_FOR_CLEARANCE:
                boolean isDestinationClear = !destinationLane.equals(blockedLane);
                // VIP ignores red lights, only checks physical blockage of destination
                if (isDestinationClear) {
                    currentState = VehicleState.CROSSING;
                    velocity = calculateVelocity(new Point(panelWidth / 2, panelHeight / 2)); // Continue towards center initially for crossing
                    System.out.println("   -> " + getLocalName() + " (VIP at " + approachLane + ") sees destination " + destinationLane + " clear. Proceeding.");
                } else {
                    System.out.println("   -> " + getLocalName() + " (VIP at " + approachLane + ") sees destination " + destinationLane + " is BLOCKED by incident. Waiting.");
                    velocity = new Point(0,0); // Stop if destination is blocked
                }
                break;

            case CROSSING:
                // Check if the vehicle has passed the center point
                boolean hasPassedCenter = false;
                switch(approachLane) {
                    case "North": hasPassedCenter = position.y >= panelHeight / 2; break;
                    case "South": hasPassedCenter = position.y <= panelHeight / 2; break;
                    case "West":  hasPassedCenter = position.x >= panelWidth / 2; break;
                    case "East":  hasPassedCenter = position.x <= panelWidth / 2; break;
                }

                if (hasPassedCenter) {
                    currentState = VehicleState.EXITING;
                    setExitVelocity(); // Change velocity towards exit
                } else {
                    velocity = calculateVelocity(new Point(panelWidth / 2, panelHeight / 2)); // Ensure moving towards center
                    move();
                }
                break;
            case EXITING:
                move();
                if (position.x < -20 || position.x > panelWidth + 20 || position.y < -20 || position.y > panelHeight + 20) {
                    doDelete();
                }
                break;
        }
    }

    private Point calculateVelocity(Point target) {
        int dx = target.x - position.x;
        int dy = target.y - position.y;
        double magnitude = Math.sqrt(dx * dx + dy * dy);
        if (magnitude < speed) return new Point(dx, dy); // Don't overshoot
        if (magnitude == 0) return new Point(0, 0);
        return new Point((int) (speed * dx / magnitude), (int) (speed * dy / magnitude));
    }


    private void move() {
        position.x += velocity.x;
        position.y += velocity.y;
    }

    private void setInitialPositionAndVelocity() {
        Map<String, Integer> dimensions = getPanelDimensions();
        int panelWidth = dimensions.get("width");
        int panelHeight = dimensions.get("height");
        int laneOffset = 80/4;

        switch (approachLane) {
            case "North": position = new Point(panelWidth / 2 - laneOffset, 0); velocity = new Point(0, speed); break;
            case "South": position = new Point(panelWidth / 2 + laneOffset, panelHeight); velocity = new Point(0, -speed); break;
            case "East": position = new Point(panelWidth, panelHeight / 2 + laneOffset); velocity = new Point(-speed, 0); break;
            case "West": position = new Point(0, panelHeight / 2 - laneOffset); velocity = new Point(speed, 0); break;
        }
    }

    private void setExitVelocity() {
        // Adjust velocity to exit smoothly
        Map<String, Integer> dimensions = getPanelDimensions();
        int panelWidth = dimensions.get("width");
        int panelHeight = dimensions.get("height");

        switch (destinationLane) {
            case "North": velocity = new Point(0, -speed); position.x = panelWidth / 2 - 80/4; break; // Adjust x pos slightly for lane
            case "South": velocity = new Point(0, speed); position.x = panelWidth / 2 + 80/4; break;
            case "East": velocity = new Point(speed, 0); position.y = panelHeight / 2 + 80/4; break;
            case "West": velocity = new Point(-speed, 0); position.y = panelHeight / 2 - 80/4; break;
        }
    }

    private void updateGUIPosition() {
        ((Map<String, Point>) Main.simulationState.get("vip_vehicles")).put(getLocalName(), position);
    }

    private void sendMessage(String content) {
        ACLMessage msg = new ACLMessage(ACLMessage.INFORM);
        msg.addReceiver(new AID(targetIntersection, AID.ISLOCALNAME));
        msg.setContent(content);
        send(msg);
    }

    private Map<String, Integer> getPanelDimensions() {
        Map<String, Integer> dims = new HashMap<>();
        dims.put("width", (Integer) Main.simulationState.getOrDefault("panel_width", 800));
        dims.put("height", (Integer) Main.simulationState.getOrDefault("panel_height", 800));
        return dims;
    }

    @Override
    protected void takeDown() {
        System.out.println("✅ VIP Vehicle " + getLocalName() + " has completed its journey. Clearing road block.");
        // --- NEW: Clear the road block ---
        sendMessage("VIP_CLEAR;" + approachLane);
        // ---
        Map<String, Point> positions = (Map<String, Point>) Main.simulationState.get("vip_vehicles");
        if (positions != null) {
            positions.remove(getLocalName());
        }
    }
}

