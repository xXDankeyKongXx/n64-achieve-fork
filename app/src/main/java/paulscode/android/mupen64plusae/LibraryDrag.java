package paulscode.android.mupen64plusae;

import android.graphics.Canvas;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** Lets players hold a card in the library and drag it to a new place or onto a folder */
final class LibraryDrag extends ItemTouchHelper.Callback {
    interface Listener {
        /** @param target A folder, or the name of the open folder to take the game out of it */
        void onDroppedOn(GalleryItem game, GalleryItem target);

        void onReordered();
    }

    private final Listener mListener;
    private View mTargetView;
    private GalleryItem mTarget;
    private boolean mMoved;

    LibraryDrag(Listener listener) {
        mListener = listener;
    }

    private static GalleryItem item(RecyclerView.ViewHolder holder) {
        return ((GalleryItem.ViewHolder) holder).item;
    }

    @Override
    public boolean isLongPressDragEnabled() {
        return false; // The library starts the drag, as holding does something else on a television
    }

    @Override
    public boolean isItemViewSwipeEnabled() {
        return false;
    }

    @Override
    public int getMovementFlags(@NonNull RecyclerView grid, @NonNull RecyclerView.ViewHolder holder) {
        return makeMovementFlags(item(holder).isHeading ? 0 : ItemTouchHelper.UP | ItemTouchHelper.DOWN
                | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0);
    }

    @Override
    public boolean canDropOver(@NonNull RecyclerView grid, @NonNull RecyclerView.ViewHolder dragged,
                               @NonNull RecyclerView.ViewHolder target) {
        // Recently played games can go in a folder, but their order is when they were played
        int first = firstMovable(((GalleryItem.Adapter) grid.getAdapter()).getItems());
        return dragged.getBindingAdapterPosition() >= first && target.getBindingAdapterPosition() >= first
                && (item(target).folderId == null || item(dragged).folderId != null);
    }

    /** @return Where the player's own order starts, after the last heading */
    static int firstMovable(List<GalleryItem> items) {
        int first = items.size();
        while (first > 0 && !items.get(first - 1).isHeading) first--;
        return first;
    }

    @Override
    public RecyclerView.ViewHolder chooseDropTarget(@NonNull RecyclerView.ViewHolder dragged,
            @NonNull List<RecyclerView.ViewHolder> targets, int x, int y) {
        // Cards must not move out of the way while over a folder
        if (mTarget != null) return null;
        // The card under the middle of the dragged one gives way
        int middleX = x + dragged.itemView.getWidth() / 2;
        int middleY = y + dragged.itemView.getHeight() / 2;
        for (RecyclerView.ViewHolder target : targets) {
            if (contains(target.itemView, middleX, middleY)) return target;
        }
        return null;
    }

    @Override
    public boolean onMove(@NonNull RecyclerView grid, @NonNull RecyclerView.ViewHolder dragged,
                          @NonNull RecyclerView.ViewHolder target) {
        List<GalleryItem> items = ((GalleryItem.Adapter) grid.getAdapter()).getItems();
        int from = dragged.getBindingAdapterPosition();
        int to = target.getBindingAdapterPosition();
        if (from < 0 || to < 0) return false;
        items.add(to, items.remove(from));
        grid.getAdapter().notifyItemMoved(from, to);
        mMoved = true;
        return true;
    }

    @Override
    public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView grid, @NonNull RecyclerView.ViewHolder holder,
                            float dX, float dY, int state, boolean active) {
        super.onChildDraw(canvas, grid, holder, dX, dY, state, active);
        if (!active) return;
        View card = holder.itemView;
        View target = targetUnder(grid, holder, card.getLeft() + dX + card.getWidth() / 2f,
                card.getTop() + dY + card.getHeight() / 2f);
        if (target == mTargetView) return;
        highlight(false);
        mTargetView = target;
        mTarget = target == null ? null : item(grid.getChildViewHolder(target));
        highlight(true);
        float size = target == null ? 1f : 0.6f; // So the folder can be seen
        card.animate().scaleX(size).scaleY(size).setDuration(100);
    }

    private static View targetUnder(RecyclerView grid, RecyclerView.ViewHolder dragged, float x, float y) {
        if (item(dragged).folderId != null) return null;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            if (child == dragged.itemView || !contains(child, x, y)) continue;
            if (item(grid.getChildViewHolder(child)).folderId != null) return child;
        }
        return null;
    }

    private static boolean contains(View view, float x, float y) {
        return x >= view.getLeft() && x < view.getRight() && y >= view.getTop() && y < view.getBottom();
    }

    private void highlight(boolean on) {
        if (mTargetView == null) return;
        float scale = on && !mTarget.isHeading ? 1.1f : 1f;
        mTargetView.animate().scaleX(scale).scaleY(scale).alpha(on ? 0.7f : 1f).setDuration(100);
    }

    @Override
    public void onSelectedChanged(RecyclerView.ViewHolder holder, int state) {
        super.onSelectedChanged(holder, state);
        if (state == ItemTouchHelper.ACTION_STATE_DRAG && holder != null) holder.itemView.setAlpha(0.85f);
    }

    @Override
    public long getAnimationDuration(@NonNull RecyclerView grid, int type, float dX, float dY) {
        return mTarget != null ? 0 : super.getAnimationDuration(grid, type, dX, dY);
    }

    @Override
    public void clearView(@NonNull RecyclerView grid, @NonNull RecyclerView.ViewHolder holder) {
        super.clearView(grid, holder);
        holder.itemView.animate().cancel();
        holder.itemView.setAlpha(1f);
        holder.itemView.setScaleX(1f);
        holder.itemView.setScaleY(1f);
        final GalleryItem dragged = item(holder);
        final GalleryItem target = mTarget;
        final boolean moved = mMoved;
        highlight(false);
        mTargetView = null;
        mTarget = null;
        mMoved = false;
        // Save the order first, as cards may have moved on the way to a folder
        if (moved) mListener.onReordered();
        if (target != null) grid.post(() -> mListener.onDroppedOn(dragged, target));
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {}
}
