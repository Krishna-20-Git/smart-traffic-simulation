package com.PRACTISE.agents;

import com.PRACTISE.main.Main;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.core.behaviours.TickerBehaviour;
import jade.core.behaviours.WakerBehaviour;
import jade.lang.acl.ACLMessage;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

public class IntelligentTrafficLightAgent extends Agent {

    private enum ControlMode { INTELLIGENT, TRADITIONAL_TIMER }
    private ControlMode currentMode = ControlMode.INTELLIGENT;

    private Map<String, String> laneStates;
    private Map<String, Integer> vehicleQueues;
    private Map<String, Boolean> axisBlockedStatus; // Tracks road axis blockage (North-South, East-West)

    private boolean isEmergencyActive = false;
    private String emergencyLane = null;
    private boolean isVipActive = false; // Tracks VIP presence
    private String vipLane = null;     // Tracks VIP lane

    private Map<String, Long> lastGreenTime; // Tracks when each *axis* last turned green
    private static final long MAX_RED_TIME = 20000; // 20 seconds max red time

    private String committedDirection = null; // Tracks current green direction (North/East)
    private long commitStartTime = 0;
    private static final long MIN_GREEN_TIME = 4000; // Commit to a direction for at least 4 seconds

    private final List<Long> waitTimes = new ArrayList<>();
    private int totalCarsPassed = 0;

    @Override
    protected void setup() {
        System.out.println("🚦 IntelligentTrafficLightAgent " + getAID().getName() + " is online.");
        laneStates = new HashMap<>();
        vehicleQueues = new HashMap<>();
        axisBlockedStatus = new HashMap<>();
        lastGreenTime = new HashMap<>();

        String[] lanes = {"North", "South", "East", "West"};
        for (String lane : lanes) {
            vehicleQueues.put(lane, 0);
            // Initialize lastGreenTime assuming all started RED at time 0
            // We track this per AXIS representative lane (North for N-S, East for E-W)
            lastGreenTime.put(lane, 0L);
        }
        axisBlockedStatus.put("North-South", false);
        axisBlockedStatus.put("East-West", false);

        switchLights("North"); // Start with North-South green

        Main.simulationState.put(getLocalName() + "_lights", new HashMap<>(laneStates));
        updateMetrics();

        addBehaviour(new ListenForEventsBehaviour());
        addBehaviour(new DecisionMakingBehaviour(this, 2000)); // Decision logic runs every 2 seconds
        addBehaviour(new ControlModeMonitor(this, 500)); // Check GUI commands frequently
    }

    /**
     * Monitors shared state for commands from the GUI (mode switch, reset).
     */
    private class ControlModeMonitor extends TickerBehaviour {
        public ControlModeMonitor(Agent a, long period) { super(a, period); }
        @Override
        protected void onTick() {
            String modeCommand = (String) Main.simulationState.get("control_mode");
            if (modeCommand != null) {
                if (modeCommand.equals("INTELLIGENT") && currentMode != ControlMode.INTELLIGENT) {
                    System.out.println("💡 " + getLocalName() + ": Switching to INTELLIGENT mode.");
                    currentMode = ControlMode.INTELLIGENT;
                } else if (modeCommand.equals("TRADITIONAL_TIMER") && currentMode != ControlMode.TRADITIONAL_TIMER) {
                    System.out.println("⏰ " + getLocalName() + ": Switching to TRADITIONAL TIMER mode.");
                    currentMode = ControlMode.TRADITIONAL_TIMER;
                }
            }
            if (Main.simulationState.containsKey("reset_metrics")) {
                resetMetrics();
                Main.simulationState.remove("reset_metrics");
            }
        }
    }

    /**
     * Listens for messages from vehicles and incident agents.
     */
    private class ListenForEventsBehaviour extends CyclicBehaviour {
        @Override
        public void action() {
            ACLMessage msg = myAgent.receive();
            if (msg != null) {
                String content = msg.getContent();
                String[] parts = content.split(";");
                String messageType = parts[0];
                String lane = (parts.length > 1) ? parts[1] : null;
                String axis = getAxis(lane);

                switch (messageType) {
                    case "APPROACHING":
                        vehicleQueues.put(lane, vehicleQueues.getOrDefault(lane, 0) + 1);
                        break;
                    case "EXITED":
                        totalCarsPassed++;
                        long waitTime = Long.parseLong(parts[1]);
                        waitTimes.add(waitTime);
                        // Correctly decrement queue count
                        if (vehicleQueues.getOrDefault(lane, 0) > 0) {
                            vehicleQueues.put(lane, vehicleQueues.get(lane) - 1);
                        }
                        updateMetrics();
                        break;
                    case "EMERGENCY_CLEAR":
                        emergencyLane = lane;
                        if (!isEmergencyActive) {
                            isEmergencyActive = true;
                            isVipActive = false; // Emergency overrides VIP
                            vipLane = null;
                            System.out.println("🚨 Emergency ("+lane+") detected! Overriding other logic.");
                            forceGreen(emergencyLane); // Immediately give green
                            myAgent.addBehaviour(new WakerBehaviour(myAgent, 10000) { // Emergency lasts 10s
                                @Override
                                protected void onWake() {
                                    System.out.println("✅ Emergency period over for "+lane+".");
                                    isEmergencyActive = false;
                                    emergencyLane = null;
                                    reset(); // Force immediate re-evaluation of lights
                                }
                            });
                        }
                        break;
                    case "VIP_APPROACHING":
                        if (!isEmergencyActive) { // VIP has lower priority than emergency
                            vipLane = lane;
                            isVipActive = true;
                            System.out.println("🔶 VIP Approaching on " + lane + ". Prioritizing.");
                            forceGreen(vipLane); // Give VIP green light immediately
                        } else {
                            System.out.println("🔶 VIP Approaching on " + lane + " but Emergency is active. VIP must wait.");
                        }
                        break;
                    case "VIP_BLOCK": // VIP message to block its axis
                        if(axis != null) axisBlockedStatus.put(axis, true);
                        break;
                    case "VIP_CLEAR": // VIP message to clear its axis block
                        vipLane = null; // VIP has passed the intersection center
                        isVipActive = false;
                        if(axis != null) axisBlockedStatus.put(axis, false);
                        System.out.println("🔶 VIP Cleared. Resuming normal operation if no emergency.");
                        reset(); // Force immediate re-evaluation of lights
                        break;
                    case "ROAD_BLOCKED": // Static incident block
                        if(axis != null) axisBlockedStatus.put(axis, true);
                        System.out.println("🚧 Road axis " + axis + " blocked by incident.");
                        break;
                    case "ROAD_CLEARED": // Static incident cleared
                        if(axis != null) axisBlockedStatus.put(axis, false);
                        System.out.println("✅ Road axis " + axis + " cleared.");
                        break;
                }
            } else {
                block();
            }
        }
    }

    /**
     * Contains the core logic for deciding when to switch traffic lights.
     */
    private class DecisionMakingBehaviour extends TickerBehaviour {
        private int timerCycle = 0;
        public DecisionMakingBehaviour(Agent a, long period) { super(a, period); }

        @Override
        protected void onTick() {
            // Priority 1: Emergency - Handled by ListenForEventsBehaviour and flags
            if (isEmergencyActive) {
                System.out.println("   (Decision Logic: Emergency Active - Holding Green for " + emergencyLane + ")");
                // Ensure the emergency lane stays green
                if (!laneStates.get(emergencyLane).equals("GREEN")) {
                    forceGreen(emergencyLane);
                }
                return;
            }
            // Priority 2: VIP - Handled by ListenForEventsBehaviour and flags
            if (isVipActive) {
                System.out.println("   (Decision Logic: VIP Active - Holding Green for " + vipLane + ")");
                // Ensure the VIP lane stays green
                if (!laneStates.get(vipLane).equals("GREEN")) {
                    forceGreen(vipLane);
                }
                return;
            }

            // Normal Operation (Intelligent or Traditional)
            if (currentMode == ControlMode.INTELLIGENT) {
                // Check if currently committed to a green light phase
                if (committedDirection != null && System.currentTimeMillis() - commitStartTime < MIN_GREEN_TIME) {
                    System.out.println("   (Decision Logic: Committed to " + committedDirection + " for "+ (MIN_GREEN_TIME/1000) +"s)");
                    return; // Respect the minimum green time commitment
                }
                committedDirection = null; // Commitment period is over, ready to re-evaluate

                // Priority 3: Starvation Prevention (Fairness)
                String starvingAxis = findStarvingAxis();
                if (starvingAxis != null) {
                    System.out.println("⚖️ Fairness Trigger: Axis " + starvingAxis + " has been RED for too long. Forcing green.");
                    switchLights(starvingAxis.equals("North-South") ? "North" : "East");
                } else {
                    // Priority 4: Traffic Pressure (Efficiency)
                    long nsPriority = calculatePriorityScore("North-South");
                    long ewPriority = calculatePriorityScore("East-West");

                    boolean nsIsRed = laneStates.get("North").equals("RED");
                    boolean ewIsRed = laneStates.get("East").equals("RED");

                    // Switch only if the RED direction has significantly higher priority
                    double switchThreshold = 1.3; // e.g., switch if 30% higher

                    if (nsIsRed && nsPriority > ewPriority * switchThreshold && !axisBlockedStatus.get("North-South")) {
                        System.out.println("💡 Efficiency Trigger: Switching lights to favor North-South (Pressure: " + nsPriority + " vs " + ewPriority + ")");
                        switchLights("North");
                    } else if (ewIsRed && ewPriority > nsPriority * switchThreshold && !axisBlockedStatus.get("East-West")) {
                        System.out.println("💡 Efficiency Trigger: Switching lights to favor East-West (Pressure: " + ewPriority + " vs " + nsPriority + ")");
                        switchLights("East");
                    } else {
                        System.out.println("   (Decision Logic: No switch needed. NS Pressure=" + nsPriority + ", EW Pressure=" + ewPriority + ")");
                    }
                }
            } else { // Traditional Timer Logic
                timerCycle++;
                if (timerCycle % 5 == 0) { // Switch every 10 seconds (5 ticks * 2s/tick)
                    String currentGreenAxis = laneStates.get("North").equals("GREEN") ? "North-South" : "East-West";
                    String targetAxis = currentGreenAxis.equals("North-South") ? "East-West" : "North-South";
                    System.out.println("⏰ Traditional Timer: Switching to " + targetAxis);
                    switchLights(targetAxis.equals("North-South") ? "North" : "East");
                }
            }
        }
    }

    /** Checks if any axis has been red for longer than MAX_RED_TIME. */
    private String findStarvingAxis() {
        long currentTime = System.currentTimeMillis();
        if (laneStates.get("North").equals("RED") && (currentTime - lastGreenTime.get("North")) > MAX_RED_TIME) {
            if (!axisBlockedStatus.get("North-South")) return "North-South";
        }
        if (laneStates.get("East").equals("RED") && (currentTime - lastGreenTime.get("East")) > MAX_RED_TIME) {
            if (!axisBlockedStatus.get("East-West")) return "East-West";
        }
        return null;
    }

    /** Calculates a priority score for an axis based on queue length and time waited. */
    private long calculatePriorityScore(String axis) {
        if (axisBlockedStatus.get(axis)) return 0;

        int queueLength = (axis.equals("North-South")) ?
                vehicleQueues.get("North") + vehicleQueues.get("South") :
                vehicleQueues.get("East") + vehicleQueues.get("West");

        String representativeLane = axis.equals("North-South") ? "North" : "East";
        long timeSinceAxisGreen = System.currentTimeMillis() - lastGreenTime.get(representativeLane);

        // If the axis is currently green, its time component is effectively small, reducing its priority to switch *away*
        if (laneStates.get(representativeLane).equals("GREEN")) {
            timeSinceAxisGreen = 1000; // Use a small base value instead of 0
        }

        // Add 1 to queue length to ensure empty lanes still gain priority over time
        return (queueLength + 1) * timeSinceAxisGreen;
    }

    /** Switches the traffic lights to favor the specified direction (North or East as representative). */
    private void switchLights(String representativeLane) {
        long currentTime = System.currentTimeMillis();
        String nsState, ewState;
        String newGreenAxis;

        if (representativeLane.equals("North") || representativeLane.equals("South")) {
            nsState = "GREEN"; ewState = "RED";
            lastGreenTime.put("North", currentTime); // Update time for the axis that turned green
            committedDirection = "North";
            newGreenAxis = "North-South";
        } else { // East or West
            nsState = "RED"; ewState = "GREEN";
            lastGreenTime.put("East", currentTime); // Update time for the axis that turned green
            committedDirection = "East";
            newGreenAxis = "East-West";
        }

        laneStates.put("North", nsState);
        laneStates.put("South", nsState);
        laneStates.put("East", ewState);
        laneStates.put("West", ewState);

        commitStartTime = currentTime; // Start the commitment timer
        Main.simulationState.put(getLocalName() + "_lights", new HashMap<>(laneStates));
    }

    /** Forces a specific lane (and its parallel counterpart) green, usually for emergencies or VIPs. */
    private void forceGreen(String greenLane) {
        long currentTime = System.currentTimeMillis();
        for (String lane : laneStates.keySet()) { laneStates.put(lane, "RED"); } // Set all red first

        String oppositeLane = getOppositeLane(greenLane);
        laneStates.put(greenLane, "GREEN");
        lastGreenTime.put(getAxisRepresentative(greenLane), currentTime); // Update axis green time

        if (oppositeLane != null) {
            laneStates.put(oppositeLane, "GREEN");
            // No need to update lastGreenTime again, axis time is set
            committedDirection = getAxisRepresentative(greenLane);
            commitStartTime = currentTime;
        } else {
            committedDirection = null;
        }

        Main.simulationState.put(getLocalName() + "_lights", new HashMap<>(laneStates));
    }

    private String getAxis(String lane) {
        if (lane == null) return null;
        return (lane.equals("North") || lane.equals("South")) ? "North-South" : "East-West";
    }

    private String getAxisRepresentative(String lane) {
        if (lane == null) return null;
        return (lane.equals("North") || lane.equals("South")) ? "North" : "East";
    }

    private String getOppositeLane(String lane) {
        if (lane == null) return null;
        switch (lane) {
            case "North": return "South";
            case "South": return "North";
            case "East": return "West";
            case "West": return "East";
            default: return null;
        }
    }

    private void updateMetrics() {
        double avgWait = waitTimes.stream().mapToLong(Long::longValue).average().orElse(0.0);
        Main.simulationState.put("avg_wait_time", String.format("%.2f", avgWait / 1000.0));
        Main.simulationState.put("total_cars_passed", String.valueOf(totalCarsPassed));
    }

    private void resetMetrics() {
        waitTimes.clear();
        totalCarsPassed = 0;
        updateMetrics();
        System.out.println("📊 Metrics have been reset.");
    }
}

