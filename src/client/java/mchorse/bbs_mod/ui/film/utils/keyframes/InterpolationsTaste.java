package mchorse.bbs_mod.ui.film.utils.keyframes;

import com.mojang.blaze3d.platform.InputConstants;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;

/**
 * Blender: T ueber dem Dope Sheet oeffnet die Interpolation der gewaehlten Keys (Tempotest T5, 2026-10-18:
 * Shift+T kostete eine Taste mehr, und Blender-Haende druecken T). Shift+T bleibt (BBS FS); ueber dem
 * Viewport bleibt T die kombinierte Transformation, die dort zuruecktritt wie G (KeyframeGreifen.ueberKeys).
 */
public final class InterpolationsTaste
{
    public static final KeyCombo TASTE = new KeyCombo("keyframes_interp_dope_sheet",
        IKey.raw("Interpolation of the selected keys (T over the dope sheet)"), InputConstants.KEY_T).categoryKey("keyframes");

    private InterpolationsTaste()
    {}

    /** Derselbe Waehler wie der Knopf im Key-Panel, an der Maus */
    public static void waehlen(UIKeyframes view)
    {
        UIKeyframeEditor editor = view.getParent(UIKeyframeEditor.class);

        if (editor != null && editor.editor != null && editor.editor.interp != null)
        {
            editor.editor.interp.clickItself();
        }
    }
}
