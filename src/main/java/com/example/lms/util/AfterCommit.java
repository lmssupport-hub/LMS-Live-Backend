package com.example.lms.util;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.CompletableFuture;

/**
 * Runs a side effect (for example sending a mail) only once the current transaction has committed,
 * so a rolled-back change never notifies anybody. It runs on its own thread, so a slow mail server
 * never delays the response. Outside a transaction it simply runs at once.
 * The task must handle its own failures: nobody is waiting for it.
 */
public final class AfterCommit {

    private AfterCommit() {
    }

    public static void runAsync(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    CompletableFuture.runAsync(task);
                }
            });
        } else {
            CompletableFuture.runAsync(task);
        }
    }
}