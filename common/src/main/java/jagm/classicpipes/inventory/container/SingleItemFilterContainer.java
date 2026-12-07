package jagm.classicpipes.inventory.container;

import jagm.classicpipes.blockentity.PipeEntity;

/** Filter container with a max stack size of 1. */
public class SingleItemFilterContainer extends FilterContainer {

    public SingleItemFilterContainer(PipeEntity pipe, int size, boolean matchComponents) {
        super(pipe, size, matchComponents);
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

}
