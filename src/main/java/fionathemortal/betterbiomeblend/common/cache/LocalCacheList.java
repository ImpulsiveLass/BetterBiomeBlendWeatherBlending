package fionathemortal.betterbiomeblend.common.cache;

import fionathemortal.betterbiomeblend.common.cache.LocalCache;
import fionathemortal.betterbiomeblend.common.cache.SliceCache;
import java.util.ArrayList;
import java.util.concurrent.locks.ReentrantLock;

public final class LocalCacheList {
    private final ReentrantLock lock = new ReentrantLock();
    private final ArrayList<LocalCache> caches = new ArrayList();

    public LocalCache newLocalCache() {
        LocalCache result = new LocalCache(Thread.currentThread());
        this.lock.lock();
        this.caches.add(result);
        this.lock.unlock();
        return result;
    }

    void lockedReleaseDeadThreadSlices(SliceCache sliceCache) {
        this.lock.lock();
        int index = 0;
        while (index < this.caches.size()) {
            LocalCache localCache = this.caches.get(index);
            if (localCache.owner.isAlive()) {
                ++index;
                continue;
            }
            sliceCache.lockedReleaseLocalSlices(localCache);
            this.caches.remove(index);
        }
        this.lock.unlock();
    }
}

