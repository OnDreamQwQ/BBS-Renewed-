package mchorse.bbs_mod.ui.film.utils.undo;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** A compound edit shares its UI snapshots in memory and on disk. Native value data stays intact. */
final class UndoJournalUi
{
    private static final String TABLE = "ui_snapshots";
    private static final String[] FIELDS = {"ub", "ua", "ui_before", "ui_after"};

    private UndoJournalUi() {}

    static MapType pack(MapType root)
    {
        Map<BaseType, Integer> ids = new IdentityHashMap<>();
        ListType snapshots = new ListType();
        visit(root, entry ->
        {
            for (String field : FIELDS)
            {
                BaseType value = entry.get(field);
                if (!(value instanceof MapType)) continue;
                Integer id = ids.get(value);
                if (id == null) { id = snapshots.size(); ids.put(value, id); snapshots.add(value); }
                entry.putInt(field, id);
            }
        });
        if (snapshots.size() > 0) root.put(TABLE, snapshots);
        return root;
    }

    static BaseType unpack(BaseType value)
    {
        if (!(value instanceof MapType root) || !root.has(TABLE)) return value;
        if (!(root.get(TABLE) instanceof ListType snapshots)) throw new IllegalArgumentException("Invalid Undo UI table");
        root.remove(TABLE);
        visit(root, entry ->
        {
            for (String field : FIELDS)
            {
                BaseType ref = entry.get(field);
                if (ref == null || ref instanceof MapType) continue;
                if (!(ref instanceof IntType)) throw new IllegalArgumentException("Invalid Undo UI reference");
                int id = entry.getInt(field);
                if (id < 0 || id >= snapshots.size() || !(snapshots.get(id) instanceof MapType))
                    throw new IllegalArgumentException("Undo UI reference outside its table");
                entry.put(field, snapshots.get(id));
            }
        });
        return root;
    }

    private static void visit(MapType entry, Consumer<MapType> action)
    {
        action.accept(entry);
        if ("cu".equals(entry.getString("t")) && entry.get("c") instanceof ListType children)
            for (BaseType child : children)
                if (child instanceof MapType map) visit(map, action);
    }
}
