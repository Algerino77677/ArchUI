package dev.hudinfo.effect;

import dev.hudinfo.config.EffectOptions;
import java.util.ArrayList;
import java.util.List;

/** Geometry only: row/column flow, category sections and an explicitly reserved overflow footer. */
public final class EffectGrid {
    private EffectGrid() {}
    public record Cell(int index, int x, int y) {}
    public record Header(EffectValue.Category category, int y) {}
    public record Plan(List<Cell> cells, List<Header> headers, int hidden, int width, int height) {}
    public static Plan plan(List<EffectValue.Category> categories, EffectOptions options, int cellWidth, int cellHeight,
            int maxWidth, int maxHeight, int headerHeight) {
        int columns = Math.max(1, Math.min(options.columns(), (maxWidth + options.spacing()) / (cellWidth + options.spacing())));
        for (int count=Math.min(options.maximumVisible(), categories.size()); count>=0; count--) {
            var cells = new ArrayList<Cell>(); var headers = new ArrayList<Header>();
            int y = 0, width = 1;
            for (int start=0; start<count;) {
                int end=count;
                if (options.groupByCategory()) {
                    end=start+1; while(end<count && categories.get(end)==categories.get(start)) end++;
                    headers.add(new Header(categories.get(start), y)); y += headerHeight;
                }
                int sectionCount=end-start, cols=Math.min(columns, sectionCount), rows=(sectionCount+cols-1)/cols;
                for (int i=0;i<sectionCount;i++) {
                    int col=options.direction()==EffectOptions.Direction.HORIZONTAL ? i%cols : i/rows;
                    int row=options.direction()==EffectOptions.Direction.HORIZONTAL ? i/cols : i%rows;
                    cells.add(new Cell(start+i, col*(cellWidth+options.spacing()), y+row*(cellHeight+options.spacing())));
                }
                width=Math.max(width, cols*cellWidth+(cols-1)*options.spacing());
                y+=rows*cellHeight+Math.max(0,rows-1)*options.spacing(); start=end;
                if(start<count) y+=options.spacing();
            }
            int hidden=categories.size()-count;
            if(hidden>0) y+=headerHeight;
            if(y<=maxHeight || count==0) return new Plan(List.copyOf(cells),List.copyOf(headers),hidden,width,Math.max(1,y));
        }
        throw new AssertionError("Unreachable grid");
    }
}
