package com.termux.shared.termux.settings.properties;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.ContextWrapper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * JVM tests for the singleton initialization of {@link TermuxAppSharedProperties}.
 *
 * {@code init} is {@code synchronized} and the {@code properties} field is {@code volatile}, so
 * concurrent callers must serialize and observe exactly one instance. The singleton is reset
 * through reflection because the tests must not depend on state left behind by other tests, and
 * the original value is restored afterwards.
 *
 * {@code init} reads the real Termux properties file paths from disk, which do not exist on the
 * JVM test host, so the parser falls back to default values. That makes the test depend on real
 * file lookups; assertions are therefore limited to "no exception escaped" and "one instance".
 */
public class TermuxAppSharedPropertiesTest {

    private static final String PROPERTIES_FIELD = "properties";
    private static final int THREAD_COUNT = 32;

    private Object originalProperties;

    @Before
    public void setUp() throws Exception {
        originalProperties = propertiesField().get(null);
        propertiesField().set(null, null);
    }

    @After
    public void tearDown() throws Exception {
        propertiesField().set(null, originalProperties);
    }

    private static Field propertiesField() throws NoSuchFieldException {
        Field field = TermuxAppSharedProperties.class.getDeclaredField(PROPERTIES_FIELD);
        field.setAccessible(true);
        return field;
    }

    /**
     * A {@link ContextWrapper} with no base context, whose {@code getApplicationContext()} returns
     * itself. The plain {@code new ContextWrapper(null)} cannot be used because the properties
     * constructor stores {@code context.getApplicationContext()}, which is {@code null} on the JVM
     * stubs and then fails when the {@code SharedProperties} constructor dereferences it.
     */
    private static ContextWrapper newContext() {
        return new ContextWrapper(null) {
            @Override
            public android.content.Context getApplicationContext() {
                return this;
            }
        };
    }

    @Test
    public void initIsSafeUnderConcurrentCalls() throws Exception {
        final CountDownLatch startLatch = new CountDownLatch(1);
        final CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);
        final List<Throwable> failures = Collections.synchronizedList(new ArrayList<Throwable>());
        final List<TermuxAppSharedProperties> instances =
            Collections.synchronizedList(new ArrayList<TermuxAppSharedProperties>());

        for (int i = 0; i < THREAD_COUNT; i++) {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startLatch.await();
                        TermuxAppSharedProperties properties =
                            TermuxAppSharedProperties.init(newContext());
                        if (properties == null)
                            failures.add(new AssertionError("init returned null"));
                        instances.add(properties);
                    } catch (Throwable t) {
                        failures.add(t);
                    } finally {
                        doneLatch.countDown();
                    }
                }
            }, "properties-init-" + i);
            thread.start();
        }

        startLatch.countDown();
        assertTrue("concurrent init did not finish in time",
            doneLatch.await(60, TimeUnit.SECONDS));

        if (!failures.isEmpty()) {
            AssertionError error = new AssertionError(
                failures.size() + " concurrent init call(s) failed, first: " + failures.get(0));
            error.initCause(failures.get(0));
            throw error;
        }

        TermuxAppSharedProperties properties = TermuxAppSharedProperties.getProperties();
        assertNotNull("getProperties() is null after concurrent init", properties);

        AtomicReference<TermuxAppSharedProperties> expected = new AtomicReference<>(instances.get(0));
        for (TermuxAppSharedProperties instance : instances) {
            assertSame("concurrent init returned more than one instance", expected.get(), instance);
        }
    }

}
