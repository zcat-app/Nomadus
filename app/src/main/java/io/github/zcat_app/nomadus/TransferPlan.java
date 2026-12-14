package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.github.zcat_app.nomadus.SavedList.Availability;
import io.github.zcat_app.nomadus.TransferFile.Item;

/** A dry run. No reader store is changed until the user confirms this exact plan. */
final class TransferPlan {
    interface Lookup { Match find(Item item) throws Exception; }
    static final class Match {
        Availability status = Availability.UNAVAILABLE;
        Item exact;
        final List<Item> choices = new ArrayList<>();
        void verified(Item item) {
            exact = item;
            status = Availability.AVAILABLE;
        }
        private final Map<Item,String> labels = new HashMap<>();

        void suggest(Item item, Book book) {
            String month = book.path.substring(book.path.lastIndexOf('_') + 1);
            if (!month.matches("[0-9]{4}-[0-9]{2}")) month = book.updated;
            String name = book.language.isEmpty() ? book.sectionName() : book.editionName();
            labels.put(item, month.isEmpty() ? name : name + " · " + month);
            choices.add(item);
            status = Availability.REVIEW;
        }

        String edition(Item item) {
            String label = labels.get(item);
            int count = 0, index = 0;
            for (Item other : choices) if (label.equals(labels.get(other))) {
                count++;
                if (other == item) index = count;
            }
            return count > 1 ? label + " (" + index + ")" : label;
        }
    }

    final TransferFile input;
    final Map<String, Match> additions = new LinkedHashMap<>();
    final Map<String, String> references = new HashMap<>();
    final List<Item> matchedEditions = new ArrayList<>();
    final List<BookmarkCollections.Group> newGroups = new ArrayList<>();
    final List<String> conflicts = new ArrayList<>();
    final int[] counts = new int[Availability.values().length];
    final byte[] snapshot;
    final String decisions;
    boolean changed;

    TransferPlan(TransferFile input, TransferFile local, Map<String,String> aliases, Lookup lookup) throws Exception {
        this.input = input;
        snapshot = local.encode(false);
        Map<String,String> identities = new HashMap<>(aliases);
        Map<String,BookmarkCollections.Group> existing = new HashMap<>();
        java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (ReaderLanguage language : ReaderLanguage.values()) names.add(language.catalog.get("Unfiled"));
        for (BookmarkCollections.Group group : local.groups) {
            existing.put(group.id, group);
            names.add(group.name);
        }
        Map<String,String> verified = new HashMap<>();
        for (Item item : local.items.values()) {
            identities.putIfAbsent(item.identity(), item.id);
            if (item.status == Availability.AVAILABLE) verified.putIfAbsent(item.verifiedKey(), item.id);
        }
        StringBuilder plan = new StringBuilder();
        for (Item item : input.items.values()) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
            Item sameId = local.items.get(item.id);
            String known = identities.get(item.identity());
            if (sameId != null) {
                TransferFile.check(sameId.identity().equals(item.identity()) || sameId.id.equals(known));
                known = sameId.id;
            }
            if (known == null) {
                Match result = lookup.find(item);
                if (result.exact != null) {
                    TransferFile.check(item.identity().equals(result.exact.identity()));
                    known = verified.putIfAbsent(result.exact.verifiedKey(), item.id);
                }
                if (known == null) {
                    counts[result.status.ordinal()]++;
                    additions.put(item.id, result);
                    known = item.id;
                } else {
                    matchedEditions.add(item);
                }
                identities.put(item.identity(), known);
                plan.append(result.status);
                if (result.exact != null) plan.append(result.exact.row);
                for (Item candidate : result.choices) plan.append(TransferFile.fingerprint(candidate.identity()));
            }
            references.put(item.id, known);
            plan.append(known);
        }
        for (BookmarkCollections.Group group : input.groups) {
            BookmarkCollections.Group localGroup = existing.get(group.id);
            if (localGroup == null) {
                String name = group.name;
                for (int i = 2; !names.add(name); i++) name = group.name + " (" + i + ")";
                if (!name.equals(group.name)) conflicts.add(group.name + " → " + name);
                newGroups.add(new BookmarkCollections.Group(group.id, name));
            } else {
                for (String id : group.members)
                    if (!localGroup.members.contains(references.get(id))) changed = true;
            }
        }
        changed |= !newGroups.isEmpty() || !additions.isEmpty();
        decisions = plan.toString();
    }

    boolean same(TransferPlan other) {
        return java.util.Arrays.equals(snapshot, other.snapshot) && decisions.equals(other.decisions)
            && changed == other.changed;
    }

    void memberships(BookmarkCollections groups, Map<String, String> keys) throws IOException {
        groups.groups.addAll(newGroups);
        for (BookmarkCollections.Group group : input.groups) {
            BookmarkCollections.Group target = groups.find(group.id);
            for (String id : group.members) {
                String key = keys.get(references.get(id));
                TransferFile.check(key != null);
                target.members.add(key);
            }
        }
    }
}
