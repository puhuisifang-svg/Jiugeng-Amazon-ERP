package com.jiugeng.erp.selection;

import com.jiugeng.erp.iam.AuthenticatedActor;

/** A request for analysis only. It neither approves nor rejects the source candidate. */
public record CandidateDraftRequested(String candidateId, String asin, String title, String category,
        String sourceUrl, String selectionReason, AuthenticatedActor actor, String researchSnapshot) {}
