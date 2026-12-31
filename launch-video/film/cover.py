import sys,json,os; from scenes import *
out,h,sm=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]); sc,cam=setup(h*9//16,h,sm); S=build()
env(S,'maghrib','open far beads',open=((-.07,.05,0),3),beads=((.02,-.17,0),0),far=((-.05,4.2,-.62),0),chair=((-.03,.86,0),-3)); seat_phone(S,(.122,-.02,0),R(-14)); 
LOOK['c']=LOOK['maghrib'][:3]+((9,(1,.56,.26),14,22),(52,(1,.68,.5)),.0,.10); light_room(S,'c'); m=bpy.data.materials[S['far']['m']].node_tree.nodes['Principled BSDF']; m.inputs['Emission Color'].default_value=lin('3A2233')
bpy.context.view_layer.update(); screen_glow(S,.12,(1,.93,.8)); sc.view_settings.exposure=1.25; s=dict(cam=(.02,-.80,.28),aim=(.014,.3,.085),lens=42,focus=(.05,-.02,.07),f=8); shoot(S,cam,s,s,0,h*9//16,h)
sc.render.image_settings.file_format='PNG'; sc.render.filepath=out+'.png'; bpy.ops.render.render(write_still=True); json.dump(dict(corners(S,cam,h*9//16,h),w=h*9//16),open(out+'.json','w'))
