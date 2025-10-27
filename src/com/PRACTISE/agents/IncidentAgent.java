package com.PRACTISE.agents;

import com.PRACTISE.main.Main;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.WakerBehaviour;
import jade.lang.acl.ACLMessage;

import java.util.Random;

/**
 * Represents a sudden incident that blocks a road for a limited time.
 * It reports the blockage, waits, and then reports that the blockage has been cleared.
 */
public class IncidentAgent extends Agent {

    // A library of realistic, random causes for traffic incidents.
    private static final String[] CAUSES = {
            "a traffic accident",
            "a vehicle breakdown",
            "severe waterlogging after rain",
            "a protest march",
            "a VIP movement",
            "road repair work"
    };

    private String targetIntersection;
    private String blockedLane;
    private String cause;

    @Override
    protected void setup() {
        Object[] args = getArguments();
        if (args != null && args.length == 2) {
            targetIntersection = (String) args[0];
            blockedLane = (String) args[1];
            cause = CAUSES[new Random().nextInt(CAUSES.length)];

            System.out.println("🚧 INCIDENT " + getAID().getName() + " has occurred at " + targetIntersection + " blocking lane " + blockedLane + " due to " + cause + ".");

            // Update the visual state map with the blocked lane and the cause
            Main.simulationState.put("incident_" + targetIntersection, blockedLane + ";" + cause);

            // Send the initial blockage report to the traffic light
            sendMessage("ROAD_BLOCKED;" + blockedLane + ";" + cause);

            // --- NEW: Add a WakerBehaviour to clear the incident after a random time ---
            long clearTime = 15000 + new Random().nextInt(15000); // Clears after 15-30 seconds
            System.out.println("   (Incident " + getLocalName() + " will clear in " + clearTime / 1000 + " seconds)");

            addBehaviour(new WakerBehaviour(this, clearTime) {
                @Override
                protected void onWake() {
                    clearIncident();
                }
            });
        }
    }

    /**
     * This method is called by the WakerBehaviour after the timer expires.
     */
    private void clearIncident() {
        System.out.println("✅ INCIDENT " + getLocalName() + " (" + cause + ") has been cleared from lane " + blockedLane + ".");
        // Send the "road cleared" message to the traffic light
        sendMessage("ROAD_CLEARED;" + blockedLane);
        // Self-terminate the agent, which will trigger the takeDown() method
        doDelete();
    }

    private void sendMessage(String content) {
        ACLMessage msg = new ACLMessage(ACLMessage.INFORM);
        msg.addReceiver(new AID(targetIntersection, AID.ISLOCALNAME));
        msg.setContent(content);
        send(msg);
    }

    /**
     * This method is automatically called when the agent is deleted.
     * It's the perfect place for cleanup.
     */
    @Override
    protected void takeDown() {
        // Clean up the visual state from the shared map
        Main.simulationState.remove("incident_" + targetIntersection);
        System.out.println("🧹 Incident agent " + getLocalName() + " is shutting down.");
    }
}

