package coopcampaign;

import arc.*;
import arc.files.Fi;
import arc.mock.*;
import arc.struct.Seq;
import arc.util.TaskQueue;

/** One non-rendering world. Only the hosting thread invokes before() and advances listeners. */
final class SimulationApp implements Application {
    private final Thread owner=Thread.currentThread();
    private final TaskQueue tasks=new TaskQueue();
    private final Seq<ApplicationListener> listeners=new Seq<>();
    private final MockGraphics graphics;
    volatile boolean done;

    SimulationApp(){
        Core.app=this;
        // Even a Steam build must never redirect the simulated world's settings to player saves.
        Core.settings=new Settings(){
            boolean pinned;
            @Override public void setDataDirectory(Fi path){
                if(!pinned){super.setDataDirectory(path);pinned=true;}
            }
        };
        Core.files=new MockFiles();
        Core.audio=new MockAudio();
        Core.graphics=graphics=new MockGraphics();
        Core.input=new MockInput();
    }
    public Thread getMainThread(){return owner;}
    public Seq<ApplicationListener> getListeners(){return listeners;}
    public ApplicationType getType(){return ApplicationType.headless;}
    public String getClipboardText(){return "";}
    public void setClipboardText(String value){}
    public void post(Runnable work){tasks.post(work);}
    public void exit(){done=true;}
    void before(){
        if(Thread.currentThread()!=owner)throw new IllegalStateException("Wrong simulation thread");
        tasks.run();graphics.updateTime();graphics.incrementFrameId();defaultUpdate();
    }
}
