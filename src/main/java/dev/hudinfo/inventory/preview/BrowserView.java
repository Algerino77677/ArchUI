package dev.hudinfo.inventory.preview;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.*;
import java.util.*;

/** A bounded visual order, never an inventory address. Positions always refer to source entries. */
public record BrowserView(List<Row> rows,int occupied) {
    public record Row(int position,PreviewSnapshot.Entry entry) {}
    public BrowserView {rows=List.copyOf(rows);}
    public static BrowserView create(PreviewSnapshot node,String query,String category,ContainerBrowserOptions.Order order){
        if(node==null||!node.known())return new BrowserView(List.of(),0);
        var search=InventorySearch.parse(query);var rows=new ArrayList<Row>();
        boolean slots=node.kind()==PreviewSnapshot.Kind.SHULKER&&order==ContainerBrowserOptions.Order.SLOT&&query.isBlank()&&category.equals("all");
        if(slots){var indexed=new HashMap<Integer,PreviewSnapshot.Entry>();for(var e:node.entries())indexed.put(e.position(),e);for(int i=0;i<27;i++)rows.add(new Row(i,indexed.get(i)));}
        else for(var e:node.entries())if(e.description()!=null&&e.description().categories().contains(category)&&search.matches(e.description().searchText()))rows.add(new Row(e.position(),e));
        if(order!=ContainerBrowserOptions.Order.SLOT){var mode=InventoryOptions.Sort.valueOf(order.name());rows.sort(InventorySort.described(mode,(Row r)->r.entry().description()).thenComparingInt(Row::position));}
        return new BrowserView(rows,(int)rows.stream().filter(r->r.entry()!=null).count());
    }
    public int maxScroll(int columns,int visibleRows){return Math.max(0,(rows.size()+columns-1)/columns-visibleRows);}
    public int indexOf(int position){for(int i=0;i<rows.size();i++)if(rows.get(i).position()==position&&rows.get(i).entry()!=null)return i;return -1;}
    /** Visual movement keeps gaps/columns; the returned value is always the original address. */
    public int navigate(int position,int columns,int dx,int dy){
        if(columns<1||dx==0&&dy==0)return position;int index=indexOf(position);if(index<0){for(int i=dx<0||dy<0?rows.size()-1:0;i>=0&&i<rows.size();i+=dx<0||dy<0?-1:1)if(rows.get(i).entry()!=null)return rows.get(i).position();return -1;}
        if(dy==0){for(int i=index+dx;i>=0&&i<rows.size();i+=dx)if(rows.get(i).entry()!=null)return rows.get(i).position();return position;}
        int column=index%columns;for(int row=index/columns+dy;row>=0&&row*columns<rows.size();row+=dy){int best=-1,distance=Integer.MAX_VALUE;for(int i=row*columns;i<Math.min(rows.size(),(row+1)*columns);i++)if(rows.get(i).entry()!=null&&Math.abs(i%columns-column)<distance){distance=Math.abs(i%columns-column);best=i;}if(best>=0)return rows.get(best).position();}return position;
    }
}
