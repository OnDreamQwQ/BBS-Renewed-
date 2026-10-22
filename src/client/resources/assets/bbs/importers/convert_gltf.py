# SPDX-License-Identifier: MIT
"""Use Blender's glTF importer and the separately installed GPL BBS exporter.

Run only in an isolated --factory-startup --disable-autoexec Blender process.
The caller supplies an explicit model and exporter directory/ZIP, never code from
the downloaded model. Unsupported animation is rejected rather than discarded.
"""
import json
import math
from pathlib import Path
import sys
import bpy
from mathutils import Matrix


def actions_for(obj):
    data = obj.animation_data
    if not data:
        return []
    result = []
    if data.action:
        result.append((data.action, data.action_slot))
    for track in data.nla_tracks:
        track.mute = True
        for strip in track.strips:
            pair = (strip.action, getattr(strip, 'action_slot', None))
            if pair not in result:
                result.append(pair)
    return result


def bake_armature(armature):
    """Sample evaluated Blender poses at BBS's 20 Hz into XYZ BOBJ curves."""
    scene = bpy.context.scene
    rest_world = armature.matrix_world.copy()
    rest_inverse = rest_world.inverted()
    sampled = []
    for action, slot in actions_for(armature):
        armature.animation_data.action = action
        if slot:
            armature.animation_data.action_slot = slot
        start, end = map(int, (math.floor(action.frame_range[0]), math.ceil(action.frame_range[1])))
        if end - start > 12000:
            raise RuntimeError('Animation exceeds 10 minutes at 20 Hz')
        frames = []
        for frame in range(start, end + 1):
            scene.frame_set(frame)
            delta = rest_inverse @ armature.matrix_world
            matrices = {p.name: delta @ p.matrix for p in armature.pose.bones}
            values = {}
            for bone in armature.data.bones:
                rest = bone.matrix_local
                pose = matrices[bone.name]
                if bone.parent:
                    rest = bone.parent.matrix_local.inverted() @ rest
                    pose = matrices[bone.parent.name].inverted() @ pose
                values[bone.name] = rest.inverted() @ pose
            frames.append((frame - start, values))
        sampled.append((action.name, frames))
    armature.animation_data_clear()
    armature.matrix_world = rest_world
    for pose in armature.pose.bones:
        pose.rotation_mode = 'XYZ'
        pose.matrix_basis = Matrix.Identity(4)
    baked = []
    for name, frames in sampled:
        armature.animation_data_create()
        armature.animation_data.action = bpy.data.actions.new(name + '_BBS20')
        previous = {}
        for frame, values in frames:
            for pose in armature.pose.bones:
                location, quaternion, scale = values[pose.name].decompose()
                pose.location = location
                pose.rotation_euler = quaternion.to_euler('XYZ', previous[pose.name]) if pose.name in previous else quaternion.to_euler('XYZ')
                previous[pose.name] = pose.rotation_euler.copy()
                pose.scale = scale
                for channel in ('location', 'rotation_euler', 'scale'):
                    pose.keyframe_insert(channel, frame=frame, group=pose.name)
        baked.append(armature.animation_data.action)
    armature.animation_data_clear()
    for pose in armature.pose.bones:
        pose.matrix_basis = Matrix.Identity(4)
    if baked:
        armature.animation_data_create()
        armature.animation_data.action = baked[0]
    return baked


def split_materials(meshes):
    for obj in meshes:
        if len(obj.data.materials) > 1:
            bpy.ops.object.select_all(action='DESELECT')
            obj.select_set(True)
            bpy.context.view_layer.objects.active = obj
            bpy.ops.object.mode_set(mode='EDIT')
            bpy.ops.mesh.select_all(action='SELECT')
            bpy.ops.mesh.separate(type='MATERIAL')
            bpy.ops.object.mode_set(mode='OBJECT')
    return [obj for obj in bpy.context.scene.objects if obj.type == 'MESH']


def textures(meshes, output):
    written = []
    for index, obj in enumerate(meshes):
        obj.name = 'mesh_' + str(index)
        material = next((m for m in obj.data.materials if m), None)
        image = None
        color = tuple(material.diffuse_color) if material else (0.8, 0.8, 0.8, 1.0)
        if material and material.use_nodes:
            principled = next((node for node in material.node_tree.nodes if node.type == 'BSDF_PRINCIPLED'), None)
            if principled:
                socket = principled.inputs['Base Color']
                color = tuple(socket.default_value)
                if socket.is_linked:
                    node = socket.links[0].from_node
                    if node.type != 'TEX_IMAGE' or not node.image:
                        raise RuntimeError('Base Color requires an unsupported procedural material')
                    image = node.image
        if image is None:
            image = bpy.data.images.new('bbs_flat_' + str(index), 1, 1, alpha=True)
            image.pixels = color
        folder = output / 'textures' / obj.name
        folder.mkdir(parents=True, exist_ok=True)
        image.filepath_raw = str(folder / 'basecolor.png')
        image.file_format = 'PNG'
        image.save()
        written.append(str(folder / 'basecolor.png'))
    return written


def main():
    model, exporter = sys.argv[sys.argv.index('--') + 1:]
    model = Path(model).resolve(strict=True)
    exporter = Path(exporter).expanduser().resolve(strict=True)
    sys.path.insert(0, str(exporter))
    import io_export_bobj
    io_export_bobj.register()
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.context.scene.render.fps = 20
    bpy.ops.import_scene.gltf(filepath=str(model))
    meshes = [obj for obj in bpy.context.scene.objects if obj.type == 'MESH']
    arms = [obj for obj in bpy.context.scene.objects if obj.type == 'ARMATURE']
    if not meshes:
        raise RuntimeError('glTF has no mesh')
    if len(arms) > 1:
        raise RuntimeError('Multiple independent skeletons must be imported as separate model packages')
    for obj in meshes:
        if actions_for(obj) or (obj.data.shape_keys and actions_for(obj.data.shape_keys)):
            raise RuntimeError('Object/morph animation is not supported by this BOBJ conversion; use a bone-animated model')
    originals = list(bpy.data.actions)
    if arms:
        arm = arms[0]
        baked = bake_armature(arm)
    else:
        bpy.ops.object.armature_add()
        arm = bpy.context.object
        arm.name = 'BBS_Static'
        for pose in arm.pose.bones:
            pose.rotation_mode = 'XYZ'
        baked = []
    meshes = split_materials(meshes)
    for obj in meshes:
        world = obj.matrix_world.copy()
        weighted = any(mod.type == 'ARMATURE' and mod.object == arm for mod in obj.modifiers)
        if not weighted:
            group = obj.vertex_groups.new(name=arm.data.bones[0].name)
            group.add(list(range(len(obj.data.vertices))), 1.0, 'REPLACE')
        obj.parent = arm
        obj.matrix_world = world
    for action in originals:
        if action not in baked:
            bpy.data.actions.remove(action)
    images = textures(meshes, model.parent)
    bpy.ops.object.select_all(action='DESELECT')
    for obj in meshes + [arm]:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.context.scene.frame_set(0)
    bpy.ops.export_scene.bobj(filepath=str(model.parent / 'model.bobj'), use_selection=True)
    (model.parent / 'BBS-CONVERSION.json').write_text(json.dumps({
        'source': model.name, 'blender': bpy.app.version_string,
        'meshes': len(meshes), 'bones': len(arm.data.bones),
        'actions': [a.name for a in baked], 'textures': [Path(p).relative_to(model.parent).as_posix() for p in images],
        'materialSupport': 'base color texture/color; BBS does not reproduce glTF PBR shaders',
    }, indent=2))


if __name__ == '__main__':
    main()
