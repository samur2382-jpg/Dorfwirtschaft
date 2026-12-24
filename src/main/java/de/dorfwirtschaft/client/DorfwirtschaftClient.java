package de.dorfwirtschaft.client;

import com.google.gson.Gson;
import de.dorfwirtschaft.Net;
import de.dorfwirtschaft.View;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class DorfwirtschaftClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Open.ID, (payload, context) -> context.client().execute(() -> {
            View view = new Gson().fromJson(payload.json(), View.class);
            if (context.client().currentScreen instanceof LedgerScreen screen && screen.shows(view)) {
                screen.update(view);
            } else {
                context.client().setScreen(new LedgerScreen(view));
            }
        }));
    }
}
