package mchorse.bbs_mod.ui.assets;

import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;

/** Advances imported actions with the preview clock, independently of film playback. */
public final class UIAssetPreview extends UIFormRenderer
{
    @Override
    protected void update()
    {
        super.update();

        if (this.form != null)
        {
            this.form.update(this.entity);
        }
    }
}
