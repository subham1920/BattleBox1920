package io.github.subham1920.battlebox1920.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorLoggerTest {

    @Test
    void logEmitsSevereRecordWithAttachedThrowable() {
        List<LogRecord> records = new ArrayList<>();
        Logger testLogger = createCapturingLogger(records);
        ErrorLogger errorLogger = new ErrorLogger(testLogger);

        IOException cause = new IOException("corrupt level.dat");
        errorLogger.log("importing bbmap1", cause);

        assertEquals(1, records.size());
        LogRecord entry = records.getFirst();
        assertEquals(Level.SEVERE, entry.getLevel());
        assertTrue(entry.getMessage().contains("[BattleBox1920] Error in importing bbmap1"));
        assertSame(cause, entry.getThrown());
    }

    @Test
    void logAndNotifyLogsSevereWithoutSenderAndHandleFutureLogsAsyncFailure() {
        List<LogRecord> records = new ArrayList<>();
        Logger testLogger = createCapturingLogger(records);
        ErrorLogger errorLogger = new ErrorLogger(testLogger);

        IllegalStateException syncEx = new IllegalStateException("sync error");
        errorLogger.logAndNotify(null, "test sync context", "Operation failed.", syncEx);

        IllegalArgumentException asyncEx = new IllegalArgumentException("async failure");
        CompletableFuture<Void> failedFuture = CompletableFuture.failedFuture(asyncEx);
        errorLogger.handleFuture(failedFuture, "async DB task");

        assertEquals(2, records.size());
        assertEquals(Level.SEVERE, records.get(0).getLevel());
        assertSame(syncEx, records.get(0).getThrown());

        assertEquals(Level.SEVERE, records.get(1).getLevel());
        assertTrue(records.get(1).getMessage().contains("async DB task"));
        assertSame(asyncEx, records.get(1).getThrown());
    }

    private static Logger createCapturingLogger(List<LogRecord> sink) {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.ALL);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                sink.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return logger;
    }
}
