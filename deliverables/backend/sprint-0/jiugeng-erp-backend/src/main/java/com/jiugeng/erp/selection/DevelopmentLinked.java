package com.jiugeng.erp.selection;
/** Public notification of a new development identity, independent of the candidate identity. */
public record DevelopmentLinked(String candidateId,String projectId) {}
