package io.github.meistermods.dragonous.world;

import javax.annotation.Nullable;
import net.minecraft.world.level.Level;

/**
 * Forge captures block changes during item use, then calls onPlace only for accepted snapshots.
 * Keep side effects on the affected block entity until that decision, never in a global queue.
 */
public final class PlacementCommit {
  @Nullable private Runnable pending;

  public void submit(Level level, Runnable action) {
    if (level.captureBlockSnapshots) pending = action;
    else if (!level.restoringBlockSnapshots) action.run();
  }

  public void onPlace(Level level) {
    var action = pending;
    pending = null;
    if (action != null && !level.restoringBlockSnapshots) action.run();
  }

  public void clear() {
    pending = null;
  }
}
