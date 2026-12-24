import com.ssalab.logger.data.CollectionDuration;
public class CollectionDurationTest {
 public static void main(String[] args) {
  String[][] valid={{"0","1","1"},{"1","30","90"},{"2","0","120"},{"999","59","59999"}};
  for(String[] v:valid) if(CollectionDuration.parse(v[0],v[1])!=Integer.parseInt(v[2])) throw new AssertionError();
  String[][] invalid={{"0","0"},{"1","60"},{"-1","0"},{"1000","0"},{"","1"},{"1",""},{"a","1"},{"2147483647","0"}};
  for(String[] v:invalid) {boolean rejected=false;try{CollectionDuration.parse(v[0],v[1]);}catch(IllegalArgumentException e){rejected=true;}if(!rejected)throw new AssertionError();}
  System.out.println("Duration checks passed");
 }
}
