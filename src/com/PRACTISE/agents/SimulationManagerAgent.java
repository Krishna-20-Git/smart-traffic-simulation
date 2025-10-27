package com.PRACTISE.agents;

import com.PRACTISE.main.Main;
import jade.core.Agent;
import jade.core.behaviours.TickerBehaviour;
import jade.wrapper.AgentController;
import jade.wrapper.ContainerController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Manages the simulation by dynamically creating agents and events.
 * It is aware of the simulation state to make smarter decisions,
 * such as not spawning vehicles in blocked lanes.
 */
public class SimulationManagerAgent extends Agent {

    private long tickCounter = 0;
    private final Random random = new Random();
    private int vehicleCount = 0;
    private int incidentCount = 0;
    private int emergencyCount = 0;
    private int vipCount = 0;

    @Override
    protected void setup() {
        System.out.println("🎬 Dynamic SimulationManager " + getAID().getName() + " is online.");
        System.out.println("--- Starting Dynamic Simulation ---");

        createTrafficLightAgent("Intersection-1");

        addBehaviour(new TickerBehaviour(this, 2000) {
            @Override
            protected void onTick() {
                tickCounter++;
                System.out.println("\n--- Simulation Tick " + tickCounter + " ---");

                // 70% chance to create a new vehicle each tick
                if (random.nextDouble() < 0.7) {
                    vehicleCount++;
                    createVehicleAgent("Car-" + vehicleCount, "Intersection-1");
                }

                // After 5 ticks, 30% chance every 5 ticks to create an incident or VIP convoy
                if (tickCounter > 5 && tickCounter % 5 == 0 && random.nextDouble() < 0.30) {
                    generateIncidentOrVIP("Intersection-1");
                }

                // After 10 ticks, 15% chance every 7 ticks to create an emergency
                if (tickCounter > 10 && tickCounter % 7 == 0 && random.nextDouble() < 0.15) {
                    emergencyCount++;
                    createEmergencyVehicleAgent("Ambulance-" + emergencyCount, "Intersection-1");
                }
            }
        });
    }

    /**
     * Gets a random lane that is not currently blocked by an incident.
     * @return A valid, clear lane name, or null if all lanes are blocked.
     */
    private String getValidRandomLane() {
        String incidentInfo = (String) Main.simulationState.get("incident_Intersection-1");
        List<String> validLanes = new ArrayList<>(Arrays.asList("North", "South", "East", "West"));

        if (incidentInfo != null) {
            String blockedLane = incidentInfo.split(";")[0];
            validLanes.remove(blockedLane);
        }

        if (validLanes.isEmpty()) return null; // No valid lanes to spawn in
        return validLanes.get(random.nextInt(validLanes.size()));
    }

    private String getRandomDestination(String start) {
        List<String> destinations = new ArrayList<>(Arrays.asList("North", "South", "East", "West"));
        destinations.remove(start);
        return destinations.get(random.nextInt(destinations.size()));
    }

    /**
     * Decides whether to generate a static incident or a dynamic VIP convoy.
     * @param intersection The target intersection for the event.
     */
    private void generateIncidentOrVIP(String intersection) {
        // 30% chance for the event to be a VIP movement
        if (random.nextDouble() < 0.3) {
            vipCount++;
            createVIPVehicleAgent("VIP-" + vipCount, intersection);
        } else { // 70% chance for a regular incident
            incidentCount++;
            createIncidentAgent("Incident-" + incidentCount, intersection);
        }
    }

    private void createTrafficLightAgent(String name) {
        try {
            getContainerController().createNewAgent(name, IntelligentTrafficLightAgent.class.getName(), null).start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void createVehicleAgent(String name, String intersection) {
        try {
            String approachLane = getValidRandomLane();
            if (approachLane == null) {
                System.out.println("!! All lanes are blocked. Cannot create new regular vehicle.");
                return;
            }
            String destinationLane = getRandomDestination(approachLane);
            Object[] args = {intersection, approachLane, destinationLane};
            getContainerController().createNewAgent(name, VehicleAgent.class.getName(), args).start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void createIncidentAgent(String name, String intersection) {
        try {
            String blockedLane = getValidRandomLane();
            if(blockedLane == null) return; // Don't block the last available lane
            Object[] args = {intersection, blockedLane};
            getContainerController().createNewAgent(name, IncidentAgent.class.getName(), args).start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void createVIPVehicleAgent(String name, String intersection) {
        try {
            String approachLane = getValidRandomLane();
            if(approachLane == null) {
                System.out.println("!! All lanes are blocked. Cannot create new VIP vehicle.");
                return;
            }
            String destinationLane = getRandomDestination(approachLane);
            Object[] args = {intersection, approachLane, destinationLane};
            getContainerController().createNewAgent(name, VIPVehicleAgent.class.getName(), args).start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void createEmergencyVehicleAgent(String name, String intersection) {
        try {
            String approachLane = getValidRandomLane();
            if(approachLane == null) {
                System.out.println("!! All lanes are blocked. Cannot create new emergency vehicle.");
                return;
            }
            String destinationLane = getRandomDestination(approachLane);
            Object[] args = {intersection, approachLane, destinationLane};
            getContainerController().createNewAgent(name, EmergencyVehicleAgent.class.getName(), args).start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

