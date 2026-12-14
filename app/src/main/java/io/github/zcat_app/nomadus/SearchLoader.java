package io.github.zcat_app.nomadus;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs one load of a search list. The sources of each attempt are read at the same time; once all
 * have reported, the session says whether another attempt follows. No Android classes.
 */
final class SearchLoader {
    interface Done {
        /** Called on the screen's thread when the load has ended. A load that was left still reports here. */
        void loaded(SearchSession search, SearchSession.Pane pane, SearchSession.Action action, int run);
    }

    private final Executor sources, screen;

    /** {@code sources} reads pages; {@code screen} receives the end of a load. */
    SearchLoader(Executor sources, Executor screen) {
        this.sources = sources;
        this.screen = screen;
    }

    void load(SearchSession search, SearchSession.Pane pane, SearchSession.Action action, Done done) {
        int run = search.begin(pane, action);
        if (run >= 0) attempt(search, pane, action, run, search.targets(pane, action), done);
    }

    private void attempt(SearchSession search, SearchSession.Pane pane, SearchSession.Action action, int run,
                         List<SearchSession.Feed> feeds, Done done) {
        if (feeds.isEmpty()) {
            search.end(pane, action, run);
            screen.execute(() -> done.loaded(search, pane, action, run));
            return;
        }
        AtomicInteger waiting = new AtomicInteger(feeds.size());
        for (SearchSession.Feed feed : feeds) read(search, pane, action, run, feeds, feed, waiting, done);
    }

    private void read(SearchSession search, SearchSession.Pane pane, SearchSession.Action action, int run,
                      List<SearchSession.Feed> attempt, SearchSession.Feed feed, AtomicInteger waiting, Done done) {
        int offset = search.offset(pane, feed);
        sources.execute(() -> {
            SearchSession.Page page = null;
            Exception failure = null;
            try {
                // Obsolete work may still be queued behind the bounded network pool.
                if (search.beginRead(pane, run)) {
                    try { page = feed.read(offset); }
                    finally { search.endRead(); }
                }
            } catch (Exception unavailable) {
                failure = unavailable;
            }
            List<SearchSession.Feed> next = null;
            synchronized (search) {
                if (failure == null) search.delivered(pane, feed, run, page);
                else search.failed(pane, feed, run, failure);
                if (waiting.decrementAndGet() == 0) next = search.settled(pane, action, run, attempt);
            }
            if (next != null) attempt(search, pane, action, run, next, done);
        });
    }
}
