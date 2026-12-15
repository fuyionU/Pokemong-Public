-- Run with Aseprite in batch mode from the repository root. No scaling or quantization.
local src = 'assets/characters/pokemon-bw-character-assets/battle/'
local dest = assert(app.params.out)
local function read(path)
  local sprite=app.open(src..path..'.png')
  local im=Image(sprite.spec)
  im:drawSprite(sprite,1)
  sprite:close()
  return im
end
local function save(im,id)
  im:saveAs(dest..'/'..id..'.png')
end
-- Each row contains the original cutouts, aligned to a common 128 px baseline.
-- Arm coordinates are attachment points in the first pose, before centering.
local joints={
  hilda={17,60,9,91,1,32,-5,29,103,70},
  hilbert={10,57,3,86,-1,34,-9,28,102,67},
  cheren={10,57,2,84,-2,36,-10,30,103,67},
  professor_juniper={11,53,4,81,-2,32,-10,26,104,60},
}
local function sequence(id)
  local sheet=read('back/sheets/'..id)
  local frames=Image(640,128,ColorMode.RGB)
  local function blit(x,y,w,h,dx,dy)
    frames:drawImage(Image(sheet,Rectangle(x,y,w,h)),Point(dx,dy))
  end
  local j=joints[id]
  for f=0,2 do
    local x=f*128+36
    blit(0,0,56,128,x,0)
    if f==0 then
      blit(216,32,24,48,x+j[3],j[4]-8)
      blit(192,32,24,48,x+j[1]-7,j[2]-8)
    elseif f==1 then
      blit(192,80,32,48,x+j[5],j[6])
    else
      blit(224,80,32,48,x+j[7],j[8])
    end
  end
  blit(56,0,64,128,384+32,0)
  blit(192,0,64,32,512+j[9]-94,j[10])
  blit(120,id=='hilda' and 28 or 32,72,id=='hilda' and 100 or 96,512+26,id=='hilda' and 28 or 32)
  return frames
end
local names={'hilda','hilbert','cheren','professor_juniper'}
for i,id in ipairs(names) do save(sequence(id),id..'_back') end
local front={hilbert={'hilbert','hilbert_battle'},hilda={'hilda','hilda_battle'},
  cheren={'cheren','cheren_02','cheren_03'},bianca={'bianca_02','bianca_03','bianca'},
  n={'n','n_02','n_03'},skyla={'skyla'},clay={'clay'},alder={'alder'},iris={'iris'},grimsley={'grimsley'}}
for id,poses in pairs(front) do
  local atlas=Image(80*#poses,80,ColorMode.RGB)
  for i,key in ipairs(poses) do
    local im=read('front/poses/'..key..(key:match('_%d+$') and '' or '_01'))
    atlas:drawImage(im,Point((i-1)*80,0))
  end
  save(atlas,id)
end

-- The five hand-edited frames share Hilda's poses and registration.
-- The original action reference is a hidden, locked layer in the Aseprite file.
local bianca=app.open('tools/data/bianca_back.aseprite')
assert(bianca.width==128 and bianca.height==128 and #bianca.frames==5)
local strip=Image(640,128,ColorMode.RGB)
for i=1,5 do strip:drawSprite(bianca,i,Point((i-1)*128,0)) end
save(strip,'bianca_back')
bianca:close()
