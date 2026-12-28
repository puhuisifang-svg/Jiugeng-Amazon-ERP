package com.jiugeng.erp.iam;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A domain may register its own isolated task queue on the authenticated MCP transport. */
public interface CodexQueue {
    List<Map<String,String>> pending(CodexDelegation.Delegate delegate);
    Optional<Object> handle(CodexDelegation.Delegate delegate,String id,String operation,ObjectNode body);
}
