package dev.hudinfo.inventory;

/** Fits only in free space beside the native inventory. Never moves native slots. */
public record InventoryLayout(int x,int y,int width,int height,int cell) {
    public static InventoryLayout custom(int w,int h,int nativeLeft,int nativeWidth,boolean effects,boolean book,double scale,dev.hudinfo.config.InventoryGridOptions o){
        if(book)return null;
        boolean left=switch(o.side()){case LEFT->true;case RIGHT->false;case AUTO->effects || nativeLeft>=w-nativeLeft-nativeWidth;};
        if(!left && effects)return null;
        int available=left?nativeLeft-8:w-nativeLeft-nativeWidth-8;
        int cell=Math.max(18,(int)Math.round(o.cellSize()*scale)),gap=(int)Math.round(o.spacing()*scale);
        int width=Math.min(available,2*o.paddingX()+o.columns()*(cell+gap)-gap+(o.columns()>2?28:0));
        int height=Math.min(h-8,(int)Math.round(o.maximumHeight()*scale));
        if(width<2*o.paddingX()+2*cell+gap || height<2*o.paddingY()+90+cell)return null;
        int areaX=left?4:nativeLeft+nativeWidth+4;
        return new InventoryLayout(areaX+(int)Math.round((available-width)*o.offsetX()),4+(int)Math.round((h-8-height)*o.offsetY()),width,height,cell);
    }
    public boolean visible(){return width>=54 && height>=110;}
    public boolean contains(double mx,double my){return visible() && mx>=x && mx<x+width && my>=y && my<y+height;}
    public static InventoryLayout fit(int screenWidth,int screenHeight,int nativeLeft,int nativeWidth,boolean effects,boolean book,double scale){
        int left=nativeLeft-8,right=screenWidth-nativeLeft-nativeWidth-8;
        if(book)return new InventoryLayout(0,0,0,0,20);
        // Preserve the established left position for a centered inventory, including odd widths.
        boolean onLeft=effects || left+1>=right;
        int available=onLeft?left:right;
        int w=Math.min(available,(int)Math.round(180*scale)),h=Math.min(screenHeight-8,Math.max(110,(int)Math.round(212*scale)));
        int x=onLeft?nativeLeft-4-w:nativeLeft+nativeWidth+4;
        return new InventoryLayout(x,Math.max(4,(screenHeight-h)/2),Math.max(0,w),Math.max(0,h),Math.max(18,(int)Math.round(22*scale)));
    }
    public static InventoryLayout fit(int sw,int sh,int left,int nw,boolean effects,boolean book,double scale,int naturalHeight,java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> blocked){
        return fit(sw,sh,left,nw,effects,book,scale,naturalHeight,blocked,110);
    }
    /** Reserve native/foreign regions before choosing a side or clipping the read-only catalog height. */
    public static InventoryLayout fit(int sw,int sh,int left,int nw,boolean effects,boolean book,double scale,int naturalHeight,java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> blocked,int minimumHeight){
        var base=fit(sw,sh,left,nw,effects,book,scale);if(!base.visible()||book)return new InventoryLayout(0,0,0,0,base.cell());
        int height=Math.min(base.height(),Math.max(minimumHeight,naturalHeight));
        var sides=new java.util.ArrayList<InventoryLayout>();sides.add(base);
        boolean baseLeft=base.x()<left;
        if(!effects || !baseLeft){int available=baseLeft?sw-left-nw-8:left-8;int width=Math.min(available,(int)Math.round(180*scale));if(width>=54)sides.add(new InventoryLayout(baseLeft?left+nw+4:left-4-width,base.y(),width,base.height(),base.cell()));}
        // Preserve the previous recommendation whenever the full panel fits on either permitted side.
        for(var side:sides){var ys=new java.util.LinkedHashSet<Integer>();ys.add(Math.clamp(side.y(),4,Math.max(4,sh-height-4)));for(int y=4;y+height<=sh-4;y+=4)ys.add(y);for(int y:ys){var box=new dev.hudinfo.inventory.preview.PreviewLayout.Rect(side.x(),y,side.width(),height);if(blocked.stream().noneMatch(box::intersects))return new InventoryLayout(side.x(),y,side.width(),height,side.cell());}}
        // Dense lists may scroll in a shorter proven-free interval. Never shrink below usable chrome + one row.
        InventoryLayout best=null;
        for(var side:sides){var relevant=blocked.stream().filter(b->b.x()<side.x()+side.width()&&b.x()+b.width()>side.x()).sorted(java.util.Comparator.comparingInt(dev.hudinfo.inventory.preview.PreviewLayout.Rect::y)).toList();int cursor=4;
            for(int i=0;i<=relevant.size();i++){int end=i==relevant.size()?sh-4:Math.min(sh-4,relevant.get(i).y());int h=Math.min(height,end-cursor);if(h>=minimumHeight&&(best==null||h>best.height())){int y=Math.clamp(side.y(),cursor,end-h);best=new InventoryLayout(side.x(),y,side.width(),h,side.cell());}if(i<relevant.size())cursor=Math.max(cursor,relevant.get(i).y()+relevant.get(i).height());if(cursor>=sh-4)break;}
        }
        return best!=null?best:new InventoryLayout(0,0,0,0,base.cell());
    }
}
