package com.PRACTISE.agents;

import com.PRACTISE.main.Main;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.TickerBehaviour;
import jade.lang.acl.ACLMessage;

import java.awt.Point;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class VehicleAgent extends Agent {
    private enum VehicleState { APPROACHING, QUEUEING, WAITING_AT_LIGHT, CROSSING, EXITING }

    private String targetIntersection;
    private String approachLane;
    private String destinationLane;
    private VehicleState currentState;

    private Point position;
    private Point velocity;
    private int speed = 3;
    private int vehicleLength = 20;

    private long waitStartTime = 0;
    private long totalWaitTime = 0;

    @Override
    protected void setup() {
        Object[] args = getArguments();
        if (args != null && args.length == 3) {
            targetIntersection = (String) args[0];
            approachLane = (String) args[1];
            destinationLane = (String) args[2];
            currentState = VehicleState.APPROACHING;

            System.out.println("🚗 VehicleAgent " + getAID().getName() + " created, heading from " + approachLane + " to " + destinationLane + " via " + targetIntersection);

            setInitialPositionAndVelocity();
            Main.simulationState.computeIfAbsent("vehicles", k -> new ConcurrentHashMap<String, Point>());
            updateGUIPosition();
            sendMessage("APPROACHING;" + approachLane);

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

        int stopLineNorth = panelHeight / 2 - roadWidth / 2;
        int stopLineSouth = panelHeight / 2 + roadWidth / 2;
        int stopLineWest = panelWidth / 2 - roadWidth / 2;
        int stopLineEast = panelWidth / 2 + roadWidth / 2;

        // --- CRITICAL FIX: Check for blockage on current lane FIRST ---
        String incidentInfo = (String) Main.simulationState.get("incident_" + targetIntersection);
        String blockedLane = null;
        if (incidentInfo != null) {
            blockedLane = incidentInfo.split(";")[0];
        }
        if (approachLane.equals(blockedLane)) {
            System.out.println("   -> " + getLocalName() + " (at " + approachLane + ") is stuck behind incident. Not moving.");
            velocity = new Point(0, 0); // Stop completely
            return; // Do nothing else this tick
        }
        // --- END OF FIX ---

        switch (currentState) {
            case APPROACHING:
                boolean atStopLine = (approachLane.equals("North") && position.y >= stopLineNorth) ||
                        (approachLane.equals("South") && position.y <= stopLineSouth) ||
                        (approachLane.equals("West") && position.x >= stopLineWest) ||
                        (approachLane.equals("East") && position.x <= stopLineEast);
                if (atStopLine) {
                    currentState = VehicleState.QUEUEING;
                    getLaneQueue(approachLane).add(getLocalName());
                } else {
                    move();
                }
                break;

            case QUEUEING:
                Point targetPosition = getTargetPositionInQueue();
                double distanceToTarget = position.distance(targetPosition);

                if (distanceToTarget > speed) {
                    velocity = calculateVelocity(targetPosition);
                    move();
                } else {
                    velocity = new Point(0, 0);
                    if (isFirstInQueue()) {
                        currentState = VehicleState.WAITING_AT_LIGHT;
                        waitStartTime = System.currentTimeMillis();
                    }
                }
                break;

            case WAITING_AT_LIGHT:
                Map<String, String> lightStates = (Map<String, String>) Main.simulationState.get(targetIntersection + "_lights");
                boolean isMyLightGreen = lightStates != null && "GREEN".equals(lightStates.get(approachLane));
                boolean isDestinationClear = !destinationLane.equals(blockedLane);

                if (isMyLightGreen && isDestinationClear) {
                    totalWaitTime = System.currentTimeMillis() - waitStartTime;
                    currentState = VehicleState.CROSSING;
                    getLaneQueue(approachLane).remove(getLocalName());
                    sendMessage("EXITED;" + totalWaitTime);
                    velocity = calculateVelocity(new Point(panelWidth / 2, panelHeight / 2));
                } else {
                    if (!isMyLightGreen) {
                        System.out.println("   -> " + getLocalName() + " (at " + approachLane + ") sees RED light. Waiting.");
                    }
                    if (!isDestinationClear) {
                        System.out.println("   -> " + getLocalName() + " (at " + approachLane + ") sees destination " + destinationLane + " is BLOCKED. Waiting.");
                    }
                }
                break;

            case CROSSING:
                boolean hasCrossed = (Math.abs(panelWidth / 2 - position.x) < 5 && Math.abs(panelHeight / 2 - position.y) < 5);
                if (hasCrossed) {
                    currentState = VehicleState.EXITING;
                    setExitVelocity();
                } else {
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

    private List<String> getLaneQueue(String lane) {
        Main.simulationState.computeIfAbsent("laneQueues", k -> new ConcurrentHashMap<String, List<String>>());
        Map<String, List<String>> allQueues = (Map<String, List<String>>) Main.simulationState.get("laneQueues");
        allQueues.computeIfAbsent(lane, k -> new CopyOnWriteArrayList<>());
        return allQueues.get(lane);
    }

    private boolean isFirstInQueue() {
        List<String> queue = getLaneQueue(approachLane);
        return !queue.isEmpty() && queue.get(0).equals(getLocalName());
    }

    private Point getTargetPositionInQueue() {
        List<String> queue = getLaneQueue(approachLane);
        int myIndex = queue.indexOf(getLocalName());

        Map<String, Integer> dimensions = getPanelDimensions();
        int panelWidth = dimensions.get("width");
        int panelHeight = dimensions.get("height");
        int roadWidth = 80;
        int laneOffset = roadWidth/4;

        if (myIndex == 0) {
            switch (approachLane) {
                case "North": return new Point(panelWidth / 2 - laneOffset, panelHeight / 2 - roadWidth / 2);
                case "South": return new Point(panelWidth / 2 + laneOffset, panelHeight / 2 + roadWidth / 2);
                case "East":  return new Point(panelWidth / 2 + roadWidth / 2, panelHeight / 2 + laneOffset);
                case "West":  return new Point(panelWidth / 2 - roadWidth / 2, panelHeight / 2 - laneOffset);
            }
        } else if (myIndex > 0) {
            String carInFrontName = queue.get(myIndex - 1);
            Map<String, Point> vehiclePositions = (Map<String, Point>) Main.simulationState.get("vehicles");
            Point carInFrontPos = vehiclePositions.get(carInFrontName);

            if (carInFrontPos != null) {
                switch (approachLane) {
                    case "North": return new Point(carInFrontPos.x, carInFrontPos.y - vehicleLength);
                    case "South": return new Point(carInFrontPos.x, carInFrontPos.y + vehicleLength);
                    case "East":  return new Point(carInFrontPos.x + vehicleLength, carInFrontPos.y);
                    case "West":  return new Point(carInFrontPos.x - vehicleLength, carInFrontPos.y);
                }
            }
        }
        return position;
    }

    private Point calculateVelocity(Point target) {
        int dx = target.x - position.x;
        int dy = target.y - position.y;
        double magnitude = Math.sqrt(dx * dx + dy * dy);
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
        int laneOffset = 80 / 4;

        switch (approachLane) {
            case "North": position = new Point(panelWidth / 2 - laneOffset, 0); velocity = new Point(0, speed); break;
            case "South": position = new Point(panelWidth / 2 + laneOffset, panelHeight); velocity = new Point(0, -speed); break;
            case "East": position = new Point(panelWidth, panelHeight / 2 + laneOffset); velocity = new Point(-speed, 0); break;
            case "West": position = new Point(0, panelHeight / 2 - laneOffset); velocity = new Point(speed, 0); break;
        }
    }

    private void setExitVelocity() {
        switch (destinationLane) {
            case "North": velocity = new Point(0, -speed); break;
            case "South": velocity = new Point(0, speed); break;
            case "East": velocity = new Point(speed, 0); break;
            case "West": velocity = new Point(-speed, 0); break;
        }
    }

    private void updateGUIPosition() {
        ((Map<String, Point>) Main.simulationState.get("vehicles")).put(getLocalName(), position);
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
        getLaneQueue(approachLane).remove(getLocalName());
        Map<String, Point> vehiclePositions = (Map<String, Point>) Main.simulationState.get("vehicles");
        if (vehiclePositions != null) {
            vehiclePositions.remove(getLocalName());
        }
        System.out.println("✅ VehicleAgent " + getLocalName() + " (from " + approachLane + " to " + destinationLane + ") has completed its journey and been removed.");
    }
}

