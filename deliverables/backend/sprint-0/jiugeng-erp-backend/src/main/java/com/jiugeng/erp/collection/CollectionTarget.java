package com.jiugeng.erp.collection;

/** Implementations validate target state under a database lock and apply results in the scheduler transaction. */
public interface CollectionTarget {
    String kind();
    CollectionAdapter.Target prepare(String id);
    /** Read outside the commit transaction. A fallback must identify its actual source. */
    record Reading(String provider,CollectionAdapter.Observation observation,String reason,boolean partial) {}
    default Reading read(CollectionAdapter adapter,CollectionAdapter.Target target,String job,boolean lastAttempt){
        return new Reading(adapter.provider(),adapter.collect(target,job),"",false);
    }
    /** Return a concise change summary; empty means no notification. */
    String apply(CollectionAdapter.Target target,String provider,String jobId,CollectionAdapter.Observation observation);
}
