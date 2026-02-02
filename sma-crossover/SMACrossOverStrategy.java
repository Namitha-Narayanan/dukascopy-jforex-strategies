
package onBarExample;

import com.dukascopy.api.*;
import java.util.HashSet;
import java.util.Set;


public class SMACrossOverStrategy implements IStrategy {
    private IEngine engine;
    private IConsole console;
    private IHistory history;
    private IContext context;
    private IIndicators indicators;
    private IUserInterface userInterface;    
    private IBar previousBar;  
    private IOrder order;
            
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
    
    
    public void onStart(IContext context) throws JFException {
        this.engine = context.getEngine();
        this.console = context.getConsole();
        this.history = context.getHistory();
        this.context = context;
        this.indicators = context.getIndicators();
        this.userInterface = context.getUserInterface();
        
        //subscribe an instrument:
        Set<Instrument> instruments = new HashSet<Instrument>();
        instruments.add(myInstrument);                     
        context.setSubscribedInstruments(instruments, true);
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
             return; //quit
        }                 
                
        IEngine.OrderCommand myCommand = null;
        int candlesBefore = 2, candlesAfter = 0; 
        previousBar = myOfferSide == OfferSide.ASK ? askBar : bidBar;
        long currBarTime = previousBar.getTime();
        double[] FastSMA = indicators.sma(
               instrument, period, myOfferSide,
               IIndicators.AppliedPrice.CLOSE, 
               FastSMATimePeriod, Filter.NO_FILTER, 
               candlesBefore, currBarTime, candlesAfter);
        double[] SlowSMA = indicators.sma(
               instrument, period, myOfferSide, 
               IIndicators.AppliedPrice.CLOSE, 
               SlowSMATimePeriod, Filter.NO_FILTER, 
               candlesBefore, currBarTime, candlesAfter);                
        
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
        }
        
    }
    
    private void printMe(String toPrint){
        console.getOut().println(toPrint);
    }
}
