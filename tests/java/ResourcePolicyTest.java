package fr.studioniko.automation;
public class ResourcePolicyTest {
 public static void main(String[] args){
  check(0,512,false,80,false,0,8,491);
  check(0,4000,true,80,false,0,8,491);
  check(0,4000,false,10,false,0,8,491);
  check(0,4000,false,80,true,4,8,491);
  check(1,4000,false,20,false,0,8,491);
  check(1,4000,false,90,false,2,8,491);
  check(3,4000,false,90,false,0,8,491);
  check(1,4000,false,90,false,0,2,491);
  check(0,1300,false,90,false,0,8,1120);
  check(0,1002,false,90,false,0,8,491);
  check(1,1003,false,90,false,0,8,491);
  check(1,1799,false,90,false,0,8,491);
  check(3,1800,false,90,false,0,8,491);
  check(3,4000,false,10,true,0,8,491);
  check(1,4000,false,90,false,3,8,491);
  if(ResourcePolicy.decide(4000,false,90,true,0,8,491,true).threads!=1)throw new AssertionError("power saver ignored");
  if(ResourcePolicy.decide(4000,false,90,true,4,8,491,true).threads!=0)throw new AssertionError("critical overrides saver");
  if(ResourcePolicy.decide(4000,false,90,true,0,Integer.MIN_VALUE,491,false).threads!=1)throw new AssertionError("core overflow");
  if(ResourcePolicy.decide(Long.MAX_VALUE,false,90,true,0,8,Long.MAX_VALUE,false).threads!=0)throw new AssertionError("memory overflow");
  ResourcePolicy.RuntimeGuard g=new ResourcePolicy.RuntimeGuard();
  if(g.shouldStop(3,1))throw new AssertionError("single transient reduction");
  if(g.shouldStop(3,3))throw new AssertionError("healthy sample");
  if(g.shouldStop(3,1)||!g.shouldStop(3,1))throw new AssertionError("persistent reduction not stopped");
  g.reset();
  if(g.shouldStop(3,1))throw new AssertionError("stage reset failed");
  if(!g.shouldStop(1,0))throw new AssertionError("critical stop not immediate");
  if(g.shouldStop(1,1)||g.shouldStop(0,1)||g.shouldStop(1,3))throw new AssertionError("unnecessary stop");
  if(!g.shouldStop(0,0))throw new AssertionError("critical before stage");
  for(int initial=0;initial<=3;initial++)for(int current=0;current<=3;current++){
   int result=ResourcePolicy.stageThreads(initial,current);
   if(result!=Math.min(initial,current))throw new AssertionError("stage thread cap");
  }
  if(ResourcePolicy.modelMiB(1)!=1||ResourcePolicy.modelMiB(1048576)!=1||ResourcePolicy.modelMiB(1048577)!=2||ResourcePolicy.modelMiB(Long.MAX_VALUE)!=8796093022208L)throw new AssertionError("GGUF size rounding");
  try{ResourcePolicy.modelMiB(0);throw new AssertionError("empty model accepted");}catch(IllegalArgumentException expected){}
  System.out.println("ResourcePolicy: admission, power saver, overflow, live budget hysteresis, stage budgets and size cases PASS");
 }
 static void check(int expected,long mem,boolean low,int bat,boolean charging,int thermal,int cores,long size){int actual=ResourcePolicy.decide(mem,low,bat,charging,thermal,cores,size).threads;if(actual!=expected)throw new AssertionError(expected+" != "+actual);}
}
