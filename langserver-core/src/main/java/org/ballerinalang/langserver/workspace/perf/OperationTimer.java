/*
 *  Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com) All Rights Reserved.
 *
 *  WSO2 LLC. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied. See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */
package org.ballerinalang.langserver.workspace.perf;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Utility for timing BWM operations with JFR event emission.
 *
 * @since 1.7.0
 */
public final class OperationTimer {

    private OperationTimer() {}

    /**
     * Time an operation and emit JFR event.
     *
     * @param operation the operation name (e.g., "syntaxTree", "document")
     * @param projectRoot the project root path
     * @param action the action to time
     * @param <T> the result type
     * @return the result of the action
     */
    public static <T> T time(String operation, Path projectRoot, Supplier<T> action) {
        BWMOperationEvent event = new BWMOperationEvent();
        event.operation = operation;
        event.projectRoot = projectRoot != null ? projectRoot.toString() : "unknown";
        event.begin();
        try {
            T result = action.get();
            event.success = true;
            return result;
        } catch (Exception e) {
            event.success = false;
            throw e;
        } finally {
            event.commit();
        }
    }

    /**
     * Time an operation that returns Optional.
     *
     * @param operation the operation name
     * @param projectRoot the project root path
     * @param action the action to time
     * @param <T> the result type
     * @return the Optional result of the action
     */
    public static <T> Optional<T> timeOptional(String operation, Path projectRoot, Supplier<Optional<T>> action) {
        return time(operation, projectRoot, action);
    }
}
