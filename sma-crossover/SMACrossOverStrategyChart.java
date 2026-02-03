package charts;

import com.dukascopy.api.*;
import java.util.HashSet;
import java.util.Set;
import com.dukascopy.api.drawings.IChartObjectFactory;
import com.dukascopy.api.drawings.IOhlcChartObject;
import com.dukascopy.api.indicators.OutputParameterInfo.DrawingStyle;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;



public class SMACrossOverStrategyChart implements IStrategy{
    
    private IEngine engine;
    private IConsole console;
    private IHistory history;
    private IContext context;
    private IIndicators indicators;
    private IUserInterface userInterface;    
    private IBar previousBar;  
    private IOrder order;

    private IChart openedChart;
    private IChartObjectFactory factory;
    private int signals;
                    
    private static final int PREV = 1;
    private static final int SECOND_TO_LAST = 0;
      
    @Configurable(value="Instrument value")
    public Instrument myInstrument = Instrument.EURGBP;
    @Configurable(value="Offer Side value", obligatory=true)
    public OfferSide myOfferSide;
    @Configurable(value="Period value")
    public Period myPeriod = Period.ONE_HOUR;
     @Configurable("FastSMA time period")
    public int FastSMATimePeriod = 50;
    @Configurable("SlowSMA time period")
    public int SlowSMATimePeriod = 200;    
    @Configurable("Add OHLC Index to chart")
    public boolean addOHLC = true;
    @Configurable("Filter")
    public Filter filter = Filter.WEEKENDS;
    @Configurable("Draw SMA")
    public boolean drawSMA = true;
    @Configurable("Close chart on onStop")
    public boolean closeChart;
    
   
    
public void onStart(IContext context) throws JFException {
    this.engine = context.getEngine();
    this.console = context.getConsole();
    this.history = context.getHistory();
    this.context = context;
    this.indicators = context.getIndicators();
    this.userInterface = context.getUserInterface();
    this.openedChart = context.getChart(myInstrument);              
    this.factory = openedChart.getChartObjectFactory();

    Set<Instrument> instruments = new HashSet<Instrument>();
    instruments.add(myInstrument);                     
    context.setSubscribedInstruments(instruments, true);      

    if(drawSMA)
        if(!addToChart(openedChart)){
            printMeError("Indicators did not get plotted on chart. Check the chart values!");
        }
}

    public void onAccount(IAccount account) throws JFException {
    }

    
    public void onMessage(IMessage message) throws JFException {        
        if(message.getOrder() != null) 
            printMe("order: " + message.getOrder().getLabel() + " || message content: " + message.getContent());
    }

   
    public void onStop() throws JFException {    
    }

    public void onTick(Instrument instrument, ITick tick) throws JFException {
    }
    
        
      
    public void onBar(Instrument instrument, Period period, IBar askBar, IBar bidBar) throws JFException {     
    
        if (!instrument.equals(myInstrument) || !period.equals(myPeriod)) {
            return; 
        }                 
    
        int candlesBefore = 2, candlesAfter = 0; 
        previousBar = myOfferSide == OfferSide.ASK ? askBar : bidBar;
        long currBarTime = previousBar.getTime();
        double FastSMA[] = indicators.sma(
                instrument,
                period,
                myOfferSide,
                IIndicators.AppliedPrice.CLOSE, 
                FastSMATimePeriod,
                Filter.NO_FILTER,
                candlesBefore,
                currBarTime,
                candlesAfter
                );    
        double[] SlowSMA = indicators.sma(
                   instrument,
                   period,
                   myOfferSide, 
                   IIndicators.AppliedPrice.CLOSE, 
                   SlowSMATimePeriod,
                   Filter.NO_FILTER, 
                   candlesBefore,
                   currBarTime,
                   candlesAfter);  
                   
            IEngine.OrderCommand myCommand = null;
            printMe(String.format("Bar FastSMA Values: Second-to-last = %.5f; Last Completed = %.5f", FastSMA[SECOND_TO_LAST], FastSMA[PREV]));    
            printMe(String.format("\nBar SlowSMA Values: Second-to-last = %.5f; Last Completed = %.5f", SlowSMA[SECOND_TO_LAST], SlowSMA[PREV]));        
           
            if(FastSMA[SECOND_TO_LAST] <= SlowSMA[SECOND_TO_LAST] && FastSMA[PREV] > SlowSMA[PREV]){
                printMe("FastSMA crossed Over SlowSMA"); 
                 myCommand = IEngine.OrderCommand.BUY;
            } else if (FastSMA[SECOND_TO_LAST] >= SlowSMA[SECOND_TO_LAST]
             && FastSMA[PREV] < SlowSMA[PREV]) {
                 printMe("FastSMA crossed UNDER SlowSMA");
                    myCommand = IEngine.OrderCommand.SELL;
                }
             else {
                printMe("FastSMA and SlowSMA are running in parallel");
                return;
            }
        
            order = engine.getOrder("MyStrategyOrder");                       
            if(order != null && engine.getOrders().contains(order) && order.getOrderCommand() != myCommand){
                order.close();
                order.waitForUpdate(IOrder.State.CLOSED); //wait till the order is closed
                console.getOut().println("Order " + order.getLabel() + " is closed");            
            } 
            if(order == null || !engine.getOrders().contains(order)){            
                engine.submitOrder("MyStrategyOrder", instrument, myCommand, 0.1);
                long time = previousBar.getTime() + myPeriod.getInterval();
                IChartObject signal1 = myCommand.isLong() ? 
                        factory.createSignalUp("signalUpKey" + signals++, time, previousBar.getLow() - instrument.getPipValue()*2)
                        : factory.createSignalDown("signalDownKey" + signals++, time, previousBar.getHigh() + instrument.getPipValue()*2);
                signal1.setText(String.format("delta SMA %+.7f",FastSMA[PREV] - FastSMA[SECOND_TO_LAST]), new Font("Monospaced", Font.BOLD, 12));
                openedChart.addToMainChart(signal1);   
                
                IChartObject signal2 = myCommand.isLong() ? 
                        factory.createSignalUp("signalUpKey" + signals++, time, previousBar.getLow() - instrument.getPipValue()*2)
                        : factory.createSignalDown("signalDownKey" + signals++, time, previousBar.getHigh() + instrument.getPipValue()*2);
                signal2.setText(String.format("delta SMA %+.7f",SlowSMA[PREV] - SlowSMA[SECOND_TO_LAST]), new Font("Monospaced", Font.BOLD, 12));
                openedChart.addToMainChart(signal2); 
            }  
    
    }
    
    private void printMe(Object toPrint){
        console.getOut().println(toPrint);
    }
   
    private void printMeError(Object o){
        console.getErr().println(o);
    }
            
    private boolean addToChart(IChart chart){
        if(chart == null){
            printMeError("chart for " + myInstrument + " not opened!");    
            return false;
        } 
        if (chart.getSelectedOfferSide() != this.myOfferSide) {
            printMeError("chart offer side is not " + this.myOfferSide);
            return false;
        }  
        if (chart.getSelectedPeriod() != this.myPeriod) {
            printMeError("chart period is not " + this.myPeriod);
            return false;       
        } 
        if(chart.getFilter() != this.filter){
            printMeError("chart filter is not " + this.filter);
            return false;
        }
            
        chart.addIndicator(indicators.getIndicator("SMA"), new Object[] {FastSMATimePeriod}, 
                new Color[]{Color.BLUE}, new DrawingStyle[]{DrawingStyle.LINE}, new int[]{3});
        chart.addIndicator(indicators.getIndicator("SMA"), new Object[] {SlowSMATimePeriod}, 
                new Color[]{Color.MAGENTA}, new DrawingStyle[]{DrawingStyle.LINE}, new int[]{3});
        
          if(addOHLC){
              IOhlcChartObject ohlc = null;
                  for (IChartObject obj : chart.getAll()) {
                    if (obj instanceof IOhlcChartObject) {
                        ohlc = (IOhlcChartObject) obj;
                    }
               }
           
           if (ohlc == null) {
                ohlc = chart.getChartObjectFactory().createOhlcInformer();
                ohlc.setPreferredSize(new Dimension(100, 200));
                chart.addToMainChart(ohlc);
            }
            ohlc.setShowIndicatorInfo(true);
        }
        return true;
    }
}
