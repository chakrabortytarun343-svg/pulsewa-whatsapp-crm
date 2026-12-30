package com.pulsewa.crm;

import android.app.Application;

import com.pulsewa.crm.data.ApiClient;
import com.pulsewa.crm.data.AuthManager;
import com.pulsewa.crm.data.CrmRepository;

public class PulseWaApp extends Application {
    private static CrmRepository repository;
    private static AuthManager authManager;

    @Override
    public void onCreate() {
        super.onCreate();
        repository = new CrmRepository(this);
        authManager = new AuthManager(this);
        ApiClient.setAuthToken(authManager.getServerToken());
    }

    public static CrmRepository repo() {
        return repository;
    }

    public static AuthManager auth() {
        return authManager;
    }
}
