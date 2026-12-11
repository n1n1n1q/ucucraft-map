package sea;

/** Static plate reconstruction in authored-map cells, including relative plate velocities. */
final class PlateTerrain {
    // Center X/Z, eastward and southward motion.
    private static final double[][] PLATES = {
        {180,160,.8,.1}, {830,220,-.3,.5}, {1470,110,.7,.2}, {1930,390,-.5,.4},
        {280,810,-.7,.1}, {989,728,.85,-.2}, {1530,830,-.65,-.2},
        {160,1390,.5,-.4}, {865,1340,-.6,.3}, {1700,1420,.35,.8}
    };

    /**
     * Collision belt strength 0..1 at map-cell coordinates: where two plates converge.
     * Ore provinces use it for the gold, copper and redstone belts along the sutures.
     */
    static double suture(double x, double z) {
        if (x < 0 || z < 0 || x >= TerrainBakeExtension.SOURCE_WIDTH || z >= TerrainMap.HEIGHT) return 0;
        double px=x+40*TerrainDetail.noise(x/170.,z/170.,791);
        double pz=z+38*TerrainDetail.noise(x/200.,z/200.,792);
        int a=-1,b=-1;
        double nearest=Double.POSITIVE_INFINITY, second=nearest;
        for(int i=0;i<PLATES.length;i++) {
            double dx=px-PLATES[i][0], dz=pz-PLATES[i][1], d=dx*dx+dz*dz;
            if(d<nearest){second=nearest;b=a;nearest=d;a=i;}
            else if(d<second){second=d;b=i;}
        }
        double[] left=PLATES[a],right=PLATES[b];
        double dx=right[0]-left[0],dz=right[1]-left[1],length=Math.hypot(dx,dz);
        double distance=(second-nearest)/(2*length);
        double spreading=((right[2]-left[2])*dx+(right[3]-left[3])*dz)/length;
        if (spreading >= 0) return 0;
        return Math.exp(-Math.pow(distance/30,2)) * Math.min(1, -spreading/.5);
    }

    static float elevation(int x, int z, float base) {
        double px=x+40*TerrainDetail.noise(x/170.,z/170.,791);
        double pz=z+38*TerrainDetail.noise(x/200.,z/200.,792);
        int a=-1,b=-1;
        double nearest=Double.POSITIVE_INFINITY, second=nearest;
        for(int i=0;i<PLATES.length;i++) {
            double dx=px-PLATES[i][0], dz=pz-PLATES[i][1], d=dx*dx+dz*dz;
            if(d<nearest){second=nearest;b=a;nearest=d;a=i;}
            else if(d<second){second=d;b=i;}
        }
        double[] left=PLATES[a],right=PLATES[b];
        double dx=right[0]-left[0],dz=right[1]-left[1],length=Math.hypot(dx,dz);
        double distance=(second-nearest)/(2*length);
        double spreading=((right[2]-left[2])*dx+(right[3]-left[3])*dz)/length;
        double belt=Math.exp(-Math.pow(distance/(spreading>0?22:40),2));
        double relief=spreading>0 ? -74 : (base>63?48:-22);
        return (float)Math.clamp(base+Math.abs(spreading)*belt*relief,-48,285);
    }
}
