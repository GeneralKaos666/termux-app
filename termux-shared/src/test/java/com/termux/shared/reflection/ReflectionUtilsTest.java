package com.termux.shared.reflection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Method;

public class ReflectionUtilsTest {

    public static class Subject {
        private String mValue = "value";

        private String echo(String input) {
            return "echo:" + input;
        }
    }

    @Test
    public void invokeFieldReportsSuccess() {
        ReflectionUtils.FieldInvokeResult result = ReflectionUtils.invokeField(Subject.class, "mValue", new Subject());

        assertTrue(result.success);
        assertEquals("value", result.value);
    }

    @Test
    public void invokeMissingFieldReportsFailure() {
        ReflectionUtils.FieldInvokeResult result = ReflectionUtils.invokeField(Subject.class, "mMissing", new Subject());

        assertFalse(result.success);
        assertNull(result.value);
    }

    @Test
    public void invokeMethodReportsSuccess() {
        Method method = ReflectionUtils.getDeclaredMethod(Subject.class, "echo", String.class);

        ReflectionUtils.MethodInvokeResult result = ReflectionUtils.invokeMethod(method, new Subject(), "hi");

        assertTrue(result.success);
        assertEquals("echo:hi", result.value);
    }

    @Test
    public void invokeNullMethodReportsFailure() {
        ReflectionUtils.MethodInvokeResult result = ReflectionUtils.invokeMethod(null, new Subject(), "hi");

        assertNotNull(result);
        assertFalse(result.success);
        assertNull(result.value);
    }

    @Test
    public void invokeMethodWithFailingCallReportsFailure() {
        Method method = ReflectionUtils.getDeclaredMethod(Subject.class, "echo", String.class);

        ReflectionUtils.MethodInvokeResult result = ReflectionUtils.invokeMethod(method, new Subject());

        assertFalse(result.success);
        assertNull(result.value);
    }
}
